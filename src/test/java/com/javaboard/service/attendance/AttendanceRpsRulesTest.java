package com.javaboard.service.attendance;

import com.javaboard.domain.attendance.RpsHand;
import com.javaboard.domain.attendance.RpsResult;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.point.PointSettings;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.Map;
import java.util.random.RandomGenerator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AttendanceRpsRulesTest {

    private final AttendanceRpsSettings settings = mock(AttendanceRpsSettings.class);
    private final PointSettings points = mock(PointSettings.class);

    /** Draws the given values in order: first the server's hand (0 rock, 1 scissors, 2 paper), then the points. */
    private static RandomGenerator drawing(int... values) {
        var next = new int[]{0};
        return new RandomGenerator() {
            @Override
            public long nextLong() {
                throw new UnsupportedOperationException();
            }

            @Override
            public int nextInt(int bound) {
                return values[next[0]++];
            }
        };
    }

    private AttendanceRpsRules rules(int... values) {
        when(settings.points(RpsResult.WIN)).thenReturn(new AttendanceRpsSettings.Range(5, 6));
        when(settings.points(RpsResult.DRAW)).thenReturn(new AttendanceRpsSettings.Range(3, 3));
        when(settings.points(RpsResult.LOSE)).thenReturn(new AttendanceRpsSettings.Range(1, 1));
        when(settings.bonus(RpsResult.WIN, 3)).thenReturn(100);
        when(settings.minLength()).thenReturn(2);
        when(settings.maxLength()).thenReturn(5);
        when(points.enabled()).thenReturn(true);
        return new AttendanceRpsRules(settings, points, drawing(values));
    }

    @Test
    void handsBeatEachOtherInACircle() {
        assertThat(RpsHand.ROCK.against(RpsHand.SCISSORS)).isEqualTo(RpsResult.WIN);
        assertThat(RpsHand.SCISSORS.against(RpsHand.PAPER)).isEqualTo(RpsResult.WIN);
        assertThat(RpsHand.PAPER.against(RpsHand.ROCK)).isEqualTo(RpsResult.WIN);
        assertThat(RpsHand.ROCK.against(RpsHand.PAPER)).isEqualTo(RpsResult.LOSE);
        assertThat(RpsHand.PAPER.against(RpsHand.PAPER)).isEqualTo(RpsResult.DRAW);
    }

    @Test
    void theFormStartsWithAnyOfTheHands() {
        var view = new RpsGame.View(java.util.List.of(), java.util.List.of(), 5, 20);
        assertThat(java.util.stream.Stream.generate(view::startingHand).limit(200)).contains(RpsHand.values());
    }

    @Test
    void theStartingPhrasesFitTheStartingLengthsAndCount() {
        assertThat(AttendanceRpsSettings.DEFAULT_PHRASES.lines()).hasSizeBetween(1, AttendanceRpsSettings.MAX_PHRASES)
                .allSatisfy(phrase -> assertThat(phrase).isEqualTo(phrase.strip()).hasSizeBetween(5, 20));
    }

    @Test
    void theResultGivesItsPointsAndARunOfTheSameResultItsBonus() {
        var win = rules(1, 1).play(RpsHand.ROCK, "안녕하세요", 4, null, 0);
        assertThat(win.server()).isEqualTo(RpsHand.SCISSORS);
        assertThat(win.points().total()).as("5 + 1").isEqualTo(6);
        assertThat(win.points().streakDays()).isEqualTo(1);
        assertThat(win.points().arrivalRank()).isEqualTo(4);

        var third = rules(1, 0).play(RpsHand.ROCK, "안녕", 1, RpsResult.WIN, 2);
        assertThat(third.points().streakDays()).as("won yesterday after a day before").isEqualTo(3);
        assertThat(third.points().total()).as("5 + 100 for 3 wins in a row").isEqualTo(105);

        var draw = rules(0, 0).play(RpsHand.ROCK, "안녕", 1, RpsResult.WIN, 2);
        assertThat(draw.points().streakDays()).as("another result starts again").isEqualTo(1);
        assertThat(draw.points().total()).isEqualTo(3);
    }

    @Test
    void thePhraseAndTheHandAreChecked() {
        var rules = rules();
        assertThat(rules.phrase("  좋은 하루 ")).isEqualTo("좋은 하루");
        assertThatThrownBy(() -> rules.phrase("짧")).isInstanceOf(BusinessException.class).hasMessage(AttendanceRules.lengthText(2, 5));
        assertThatThrownBy(() -> rules.phrase("너무 길어요")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> rules.phrase(" ")).hasMessage(AttendanceRules.GREETING_REQUIRED);
        assertThat(rules.hand("paper")).isEqualTo(RpsHand.PAPER);
        assertThatThrownBy(() -> rules.hand("lizard")).hasMessage(AttendanceRpsRules.HAND_REQUIRED);
        assertThatThrownBy(() -> rules.hand(null)).hasMessage(AttendanceRpsRules.HAND_REQUIRED);
    }

    @Test
    void settingsAreReadAsPeopleWriteThem() {
        assertThat(AttendanceRpsSettings.parseRange("1-2")).contains(new AttendanceRpsSettings.Range(1, 2));
        assertThat(AttendanceRpsSettings.parseRange(" 3 ")).contains(new AttendanceRpsSettings.Range(3, 3));
        assertThat(AttendanceRpsSettings.parseRange("5-1")).isEmpty();
        assertThat(AttendanceRpsSettings.parseBonus("10:10, 15:20")).contains(Map.of(10, 10, 15, 20));
        assertThat(AttendanceRpsSettings.parseBonus("")).contains(Map.of());
        assertThat(AttendanceRpsSettings.parseBonus("10")).isEmpty();
        var hours = AttendanceRpsSettings.parseHours("6:00-23:59").orElseThrow();
        assertThat(hours.contains(LocalTime.of(23, 59, 30))).isTrue();
        assertThat(hours.contains(LocalTime.of(5, 59))).isFalse();
        assertThat(AttendanceRpsSettings.parseHours("23:00-01:00")).isEmpty();
    }

    private static com.javaboard.domain.attendance.AttendanceCheck yesterday(String game, String result, int days) {
        var check = new com.javaboard.domain.attendance.AttendanceCheck(null, null, game, "어제",
                new com.javaboard.domain.attendance.AttendancePoints(2, 0, 1, 1, 1, 0, days, 0));
        check.result(result);
        return check;
    }

    @Test
    void theGameKeepsBothHandsAndGoesOnFromYesterdaysRound() {
        var game = new RpsGame(rules(1, 0), settings);
        var move = game.read("안녕", "rock");
        assertThat(move.choice()).isEqualTo("ROCK");
        var won = game.play(move, new AttendanceGame.Turn(1, yesterday(RpsGame.KEY, "PAPER:ROCK", 2), true));
        assertThat(won.result()).isEqualTo("ROCK:SCISSORS");
        assertThat(won.points().streakDays()).as("won yesterday too").isEqualTo(3);

        var afterGreeting = new RpsGame(rules(1, 0), settings)
                .play(move, new AttendanceGame.Turn(1, yesterday(GreetingGame.KEY, null, 4), true));
        assertThat(afterGreeting.points().streakDays()).as("yesterday was no round").isEqualTo(1);

        var check = yesterday(RpsGame.KEY, "ROCK:SCISSORS", 3);
        assertThat(game.rowNote(check)).isEqualTo("✊ : ✌️ 승, 3 연승");
        assertThat(game.resultView(check).result()).isEqualTo(RpsResult.WIN);
        assertThat(game.resultView(check).words()).isEqualTo("회원 바위, 사이트 가위, 승");
        assertThat(game.resultView(check).run()).isEqualTo("3 연승");
        assertThat(game.pointsNote(check)).as("the run, with its bonus").startsWith("3 연승");
        assertThat(game.runLabel(3, "PAPER:PAPER")).isEqualTo("3 연무");
        assertThat(game.summary(Map.of("ROCK:SCISSORS", 2L, "PAPER:ROCK", 1L, "ROCK:PAPER", 4L)))
                .isEqualTo("승 3명 / 무 0명 / 패 4명");
        assertThat(game.resultView(yesterday(RpsGame.KEY, "broken", 1))).as("an unreadable result").isNull();
        assertThat(game.pointsNote(yesterday(RpsGame.KEY, "broken", 1))).isNull();
    }
}
