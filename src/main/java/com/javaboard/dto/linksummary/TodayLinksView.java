package com.javaboard.dto.linksummary;

import com.javaboard.dto.common.PageNavigation;
import com.javaboard.service.board.ArticleQueryService.RecentArticle;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * A page of "오늘의 링크": the links by the day they were posted, the newest first.
 *
 * @param days   the days with their links, as far as they are on this page
 * @param search what was searched for; {@link LinkSearch#NONE} for all links
 * @param total  how many a search found, up to {@code stoppedAt}
 * @param stoppedAt how many of a search's results may be looked through when there are more, else 0
 */
public record TodayLinksView(List<Day> days, PageNavigation navigation, LinkSearch search, int total, int stoppedAt) {

    /**
     * One link.
     *
     * @param id     what its opening is counted by
     * @param day    "어제", "12월 30일" for one that is not of today; {@code null} for today's
     * @param opens  how often it was opened, once a day per browser
     * @param post   the post it is in, made without a viewer
     */
    public record Item(Long id, String address, String source, String title, String summary, long opens, Instant postedAt,
                       String day, RecentArticle post) {
    }

    /** @param name "오늘", "어제" or the date */
    public record Day(LocalDate date, String name, List<Item> links) {

        /** The day's own page. */
        public String path() {
            return pathOf(date);
        }
    }

    /**
     * A day's own page: the name of the day with its year for its title, and the days before and after it that have links
     * ({@code null}: none).
     */
    public record OneDay(LocalDate date, String fullName, TodayLinksView links, Day before, Day after) {

        public String path() {
            return pathOf(date);
        }
    }

    public static final String PATH = "/links";

    static String pathOf(LocalDate date) {
        return PATH + "/" + date;
    }

    public boolean empty() {
        return days.isEmpty();
    }

    /** What the page has, for its description: the first titles. */
    public String titles() {
        return String.join(", ", days.stream().flatMap(day -> day.links().stream()).map(Item::title).filter(Objects::nonNull).limit(5).toList());
    }
}
