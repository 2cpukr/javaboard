package com.javaboard.dto.attendance;

import com.javaboard.dto.member.MemberCardView;
import org.springframework.data.domain.Page;

import java.util.List;

/**
 * The attendance page: the month's calendar with the member's days, whether they may attend today and today's
 * result, the rules in numbers, the greetings and this week's ranking.
 *
 * @param attend       null for visitors and administrators (they do not attend)
 * @param listDay      the day whose attendance the list shows, in arrival order ("12월 18일")
 * @param listDate     that day as yyyy-MM-dd (for the list's page links)
 * @param pointsOn     whether the point system is on (members cannot attend while it is off)
 * @param open         whether members may attend now (attendance hours)
 */
public record AttendancePage(Calendar calendar, Attend attend, boolean pointsOn, Game game, Page<Greeting> greetings,
                             Ranking ranking, Today today, String listDay, String listDate, boolean open) {

    /**
     * The site's attendance game ({@code AttendanceGame}): its key and name, the template with its fragments
     * ({@code form(view)}, {@code result(view)}, {@code rules(view)}) and what they get.
     */
    public record Game(String key, String label, String template, Object view) {
    }

    /** The list's page links: the listed day and the page ({@code fragments/board :: pagination}). */
    public String link(int page) {
        return "?date=" + listDate + "&page=" + page;
    }

    /** Whether the list shows today (the calendar's today cell is the listed day): "오늘" rather than "이 날짜에". */
    public boolean listIsToday() {
        return calendar != null && calendar.weeks().stream().flatMap(List::stream)
                .anyMatch(day -> day.today() && listDate != null && listDate.equals(day.date()));
    }

    /** Today's attendance count and the game's results counted in one line (null when the game has none). */
    public record Today(long members, String summary) {
    }

    public record Calendar(String title, String previous, String next, List<List<Day>> weeks) {
    }

    /** One calendar cell; {@code day} 0 is an empty cell before the 1st or after the last day. */
    public record Day(int day, boolean attended, boolean today, String date) {
    }

    /** The member's state today: may attend, or what they got (null until they attend). */
    public record Attend(boolean canAttend, Result result) {
    }

    /**
     * Today's attendance: its points, what the game says beside them ({@code note}, e.g. "3 연승 +5점", or null) and the
     * game's own part ({@code result(view)} of {@code template}).
     */
    public record Result(int points, String note, boolean deleted, String template, Object view) {
    }

    /** The greeting game's rules ({@code GreetingGame}). */
    public record Rules(int minLength, int maxLength, int minPoints, int maxPoints, int multiplier,
                        List<Integer> arrivalBonuses, int streakDays, int streakBonus, boolean pointsOn) {

        /** The greeting's length as people read it: "5~20자". */
        public String lengthText() {
            return minLength + "~" + maxLength + "자";
        }

        /** The random points as people read them: "3점" or "1~10점". */
        public String randomText() {
            return minPoints == maxPoints ? minPoints + "점" : minPoints + "~" + maxPoints + "점";
        }

        /** The arrival bonuses with equal neighbours joined: "1등 100점, 2등 50점, 4~10등 10점"; ranks with 0 left out. */
        public String arrivalText() {
            var text = new StringBuilder();
            int start = 0;
            for (int i = 1; i <= arrivalBonuses.size(); i++) {
                if (i < arrivalBonuses.size() && arrivalBonuses.get(i).equals(arrivalBonuses.get(start))) {
                    continue;
                }
                int bonus = arrivalBonuses.get(start);
                if (bonus > 0) {
                    text.append(text.isEmpty() ? "" : ", ").append(start + 1)
                            .append(i - 1 > start ? "~" + i : "").append("등 ").append(bonus).append("점");
                }
                start = i;
            }
            return text.toString();
        }
    }

    /**
     * One attendance in the day's list: {@code note} is the game's line after the time (e.g. "3일 연속"), {@code badge}
     * a short mark beside the points or null. With a {@code view}, the game's {@code template} draws the result before the
     * greeting instead (fragment {@code row(view, initial)}).
     */
    public record Greeting(Long id, String nickname, Integer level, String greeting, int points, String game,
                           String note, String badge, int arrivalRank, String time, boolean mine,
                           String template, Object view) {

        /** The first letter of the nickname, for the member's small tile. */
        public String initial() {
            return MemberCardView.initial(nickname);
        }
    }

    public record Ranking(String title, List<Rank> rows, String note) {
    }

    /** A ranked member: the week's points and days, or with a game ranking runs their longest run ({@code run}). */
    public record Rank(int rank, String nickname, Integer level, long points, long days, String run) {
    }
}
