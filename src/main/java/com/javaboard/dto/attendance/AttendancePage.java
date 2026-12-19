package com.javaboard.dto.attendance;

import com.javaboard.domain.attendance.RpsHand;
import com.javaboard.domain.attendance.RpsResult;
import org.springframework.data.domain.Page;

import java.util.List;

/**
 * The attendance page: the month's calendar with the member's days, whether they may attend today and today's
 * result, the rules in numbers, the greetings and this week's ranking.
 *
 * @param attend       null for visitors and administrators (they do not attend)
 * @param listDay      the day whose attendance the list shows, in arrival order ("12월 18일")
 * @param listDate     that day as yyyy-MM-dd (for the list's page links)
 * @param open         whether members may attend now (attendance hours)
 */
public record AttendancePage(Calendar calendar, Attend attend, Rules rules, Page<Greeting> greetings,
                             Ranking ranking, Rps rps, Today today, String listDay, String listDate, boolean open) {

    /** The rock-paper-scissors attendance (null when the site uses greetings). */
    public record Rps(List<String> rules, List<String> phrases, int minLength, int maxLength) {
        public List<RpsHand> hands() {
            return List.of(RpsHand.values());
        }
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

    /** Today's attendance count and, with rock-paper-scissors, how many won, drew and lost. */
    public record Today(long members, long wins, long draws, long losses) {
    }

    public record Calendar(String title, String previous, String next, List<List<Day>> weeks) {
    }

    /** One calendar cell; {@code day} 0 is an empty cell before the 1st or after the last day. */
    public record Day(int day, boolean attended, boolean today, String date) {
    }

    /** The member's state today: may attend, or what they got (null until they attend). */
    public record Attend(boolean canAttend, Result result) {
    }

    public record Result(int typedLength, int drawnLength, boolean matched, int randomPoints, int multiplier,
                         int arrivalRank, int arrivalBonus, int streakDays, int streakBonus, int points,
                         boolean deleted, RpsHand hand, RpsHand server, RpsResult result) {
    }

    public record Rules(int greetingLength, int minPoints, int maxPoints, int multiplier, List<Integer> arrivalBonuses,
                        int streakDays, int streakBonus, boolean pointsOn) {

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

    public record Greeting(Long id, String nickname, Integer level, String greeting, int points, boolean matched,
                           int multiplier, int arrivalRank, int streakDays, String time, boolean mine,
                           RpsHand hand, RpsHand server, RpsResult result) {
    }

    public record Ranking(String title, List<Rank> rows) {
    }

    /** A ranked member: the week's points and days, or with rock-paper-scissors their longest run ({@code run}). */
    public record Rank(int rank, String nickname, Integer level, long points, long days, String run) {
    }
}
