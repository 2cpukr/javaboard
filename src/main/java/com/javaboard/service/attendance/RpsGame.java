package com.javaboard.service.attendance;

import com.javaboard.domain.attendance.AttendanceCheck;
import com.javaboard.domain.attendance.RpsHand;
import com.javaboard.domain.attendance.RpsResult;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Rock-paper-scissors attendance: a hand ({@code choice}: ROCK, SCISSORS or PAPER) and a phrase; the server's hand is
 * drawn when the member attends ({@link AttendanceRpsRules}, settings {@link AttendanceRpsSettings}). The result kept
 * is the two hands, "ROCK:SCISSORS"; days in a row count the same result.
 */
@Component
public class RpsGame implements AttendanceGame {

    public static final String KEY = "rps";

    /** The form and the rules: the rules as sentences, the suggested phrases and the phrase's length. */
    public record View(List<String> rules, List<String> phrases, int minLength, int maxLength) {
        public List<RpsHand> hands() {
            return List.of(RpsHand.values());
        }

        /** The hand picked when the form opens, another one each time; the member may change it. */
        public RpsHand startingHand() {
            return hands().get(ThreadLocalRandom.current().nextInt(hands().size()));
        }
    }

    /** Today's round: both hands, the result and the run. */
    public record Result(RpsHand hand, RpsHand server, RpsResult result, int streakDays, int streakBonus) {

        /** The run of the same result, e.g. "3 연승". */
        public String run() {
            return result.run(streakDays);
        }

        /** The round in words, for screen readers. */
        public String words() {
            return "회원 " + hand.label() + ", 사이트 " + server.label() + ", " + result.label();
        }
    }

    /** A kept result read back. */
    record Round(RpsHand hand, RpsHand server) {
        RpsResult result() {
            return hand.against(server);
        }

        String text() {
            return hand.name() + ":" + server.name();
        }

        static Round of(String value) {
            if (value == null) {
                return null;
            }
            var parts = value.split(":");
            try {
                return parts.length == 2 ? new Round(RpsHand.valueOf(parts[0]), RpsHand.valueOf(parts[1])) : null;
            } catch (IllegalArgumentException unknown) {
                return null;
            }
        }
    }

    private final AttendanceRpsRules rules;
    private final AttendanceRpsSettings settings;

    public RpsGame(AttendanceRpsRules rules, AttendanceRpsSettings settings) {
        this.rules = rules;
        this.settings = settings;
    }

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public String label() {
        return "가위바위보";
    }

    @Override
    public int order() {
        return 20;
    }

    @Override
    public String template() {
        return "fragments/attendance-games/rps";
    }

    @Override
    public View view() {
        return new View(rules.ruleLines(), settings.phrases(), settings.minLength(), settings.maxLength());
    }

    @Override
    public List<String> ruleLines() {
        var lines = new ArrayList<>(rules.ruleLines());
        lines.add("덕담을 지우면 받은 포인트를 돌려놓습니다.");
        return lines;
    }

    @Override
    public Move read(String text, String choice) {
        var hand = rules.hand(choice);
        return new Move(rules.phrase(text), hand.name());
    }

    @Override
    public Outcome play(Move move, Turn turn) {
        var hand = RpsHand.valueOf(move.choice());
        var yesterday = turn.yesterdayPlayed(KEY) ? Round.of(turn.yesterday().getGameResult()) : null;
        var play = rules.play(hand, move.text(), turn.rank(), yesterday == null ? null : yesterday.result(),
                yesterday == null ? 0 : turn.yesterday().getStreakDays());
        return new Outcome(play.points(), new Round(hand, play.server()).text());
    }

    @Override
    public Result resultView(AttendanceCheck check) {
        var round = Round.of(check.getGameResult());
        return round == null ? null
                : new Result(round.hand(), round.server(), round.result(), check.getStreakDays(), check.getStreakBonus());
    }

    /** The run, with what it added to the points. */
    @Override
    public String pointsNote(AttendanceCheck check) {
        var result = resultView(check);
        return result == null ? null
                : result.run() + (result.streakBonus() > 0 ? " +" + result.streakBonus() + "점" : "");
    }

    @Override
    public String rowNote(AttendanceCheck check) {
        var round = Round.of(check.getGameResult());
        return round == null ? check.getStreakDays() + "일 연속"
                : round.hand().symbol() + " : " + round.server().symbol() + " " + round.result().label() + ", "
                + round.result().run(check.getStreakDays());
    }

    @Override
    public boolean drawsRows() {
        return true;
    }

    @Override
    public boolean summarizesResults() {
        return true;
    }

    @Override
    public String summary(Map<String, Long> results) {
        var counts = new java.util.EnumMap<RpsResult, Long>(RpsResult.class);
        results.forEach((value, count) -> {
            var round = Round.of(value);
            if (round != null) {
                counts.merge(round.result(), count, Long::sum);
            }
        });
        return "승 " + counts.getOrDefault(RpsResult.WIN, 0L) + "명 / 무 " + counts.getOrDefault(RpsResult.DRAW, 0L)
                + "명 / 패 " + counts.getOrDefault(RpsResult.LOSE, 0L) + "명";
    }

    @Override
    public boolean ranksByRuns() {
        return true;
    }

    @Override
    public String runLabel(int days, String result) {
        var round = Round.of(result);
        return round == null ? days + "일" : round.result().run(days);
    }

    @Override
    public String rankingNote() {
        return "이번 주 같은 결과(승·무·패)가 가장 길게 이어진 순서입니다.";
    }
}
