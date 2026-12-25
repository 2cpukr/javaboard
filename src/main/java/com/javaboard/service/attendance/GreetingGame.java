package com.javaboard.service.attendance;

import com.javaboard.domain.attendance.AttendanceCheck;
import com.javaboard.dto.attendance.AttendancePage;
import com.javaboard.service.point.policy.PointText;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * The greeting attendance (the default game): a greeting within the length limit; the server draws a length and the
 * random points; a matching length multiplies them; the first members of the day and every N days in a row (any
 * attendance not deleted) get a bonus ({@link AttendanceRules}, settings {@link AttendanceSettings} and the length of {@link AttendanceRpsSettings}).
 */
@Component
public class GreetingGame implements AttendanceGame {

    public static final String KEY = "greeting";

    /** Today's greeting result: the lengths, the random points, the arrival and the days in a row. */
    public record Result(int typedLength, int drawnLength, boolean matched, int randomPoints, int multiplier,
                         int arrivalRank, int arrivalBonus, int streakDays, int streakBonus) {
    }

    private final AttendanceRules rules;
    private final AttendanceSettings settings;
    private final AttendanceRpsSettings lengths;

    public GreetingGame(AttendanceRules rules, AttendanceSettings settings, AttendanceRpsSettings lengths) {
        this.rules = rules;
        this.settings = settings;
        this.lengths = lengths;
    }

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public String label() {
        return "덕담 글자수 맞히기";
    }

    @Override
    public int order() {
        return 10;
    }

    @Override
    public String template() {
        return "fragments/attendance-games/greeting";
    }

    @Override
    public AttendancePage.Rules view() {
        return new AttendancePage.Rules(lengths.minLength(), lengths.maxLength(), settings.minPoints(),
                settings.maxPoints(), settings.multiplier(), settings.arrivalBonuses(), settings.streakDays(), settings.streakBonus(), true);
    }

    @Override
    public List<String> ruleLines() {
        var rules = view();
        var lines = new ArrayList<String>();
        lines.add("하루 한 번 덕담(" + rules.lengthText() + ")을 쓰고 출석하면 " + rules.randomText() + " 중 무작위로 받습니다.");
        if (rules.multiplier() > 1) {
            lines.add("덕담 글자 수가 출석할 때 " + rules.lengthText() + " 중에서 뽑힌 수와 같으면 기본 점수가 " + rules.multiplier() + "배가 됩니다.");
        }
        if (!rules.arrivalText().isEmpty()) {
            lines.add("먼저 출석한 순서대로 더 받습니다: " + rules.arrivalText() + ".");
        }
        if (rules.streakDays() > 0 && rules.streakBonus() > 0) {
            lines.add(rules.streakDays() + "일 연속으로 출석할 때마다 " + PointText.plain(rules.streakBonus()) + "을 더 받습니다.");
        }
        lines.add("덕담을 지우면 받은 포인트를 돌려놓습니다.");
        return lines;
    }

    @Override
    public Move read(String text, String choice) {
        return new Move(rules.greeting(text), null);
    }

    @Override
    public Outcome play(Move move, Turn turn) {
        var yesterday = turn.yesterday();
        int daysInRow = yesterday == null || yesterday.isDeleted() ? 1 : yesterday.getStreakDays() + 1;
        return new Outcome(rules.draw(move.text(), turn.rank(), daysInRow), null);
    }

    @Override
    public Result resultView(AttendanceCheck check) {
        return new Result(check.getTypedLength(), check.getDrawnLength(), matched(check), check.getRandomPoints(),
                check.getMultiplier(), check.getArrivalRank(), check.getArrivalBonus(), check.getStreakDays(),
                check.getStreakBonus());
    }

    @Override
    public String rowNote(AttendanceCheck check) {
        return check.getStreakDays() + "일 연속";
    }

    @Override
    public String rowBadge(AttendanceCheck check) {
        return matched(check) && check.getMultiplier() > 1 ? check.getMultiplier() + "배" : null;
    }

    private static boolean matched(AttendanceCheck check) {
        return check.getTypedLength() == check.getDrawnLength();
    }
}
