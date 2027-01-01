package com.javaboard.dto.linksummary;

import com.javaboard.dto.common.PageNavigation;
import com.javaboard.service.board.ArticleQueryService.RecentArticle;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * A page of "오늘의 링크": the links, those of the newest posts first.
 *
 * @param links  those on this page
 * @param search what was searched for; {@link LinkSearch#NONE} for all links
 * @param total  how many a search found, up to {@code stoppedAt}
 * @param stoppedAt how many of a search's results may be looked through when there are more, else 0
 */
public record TodayLinksView(List<Item> links, PageNavigation navigation, LinkSearch search, int total, int stoppedAt) {

    /**
     * One link.
     *
     * @param id     what its opening is counted by; {@code null}: it was not read yet, and is not counted
     * @param title  {@code null}: only the address is known
     * @param summary {@code null}: there is none
     * @param opens  how often it was opened, once a day per browser
     * @param day    the day its post was written
     * @param written when that was, day and time ("12-31 08:10")
     * @param post   the post it is in, made without a viewer
     */
    public record Item(Long id, String address, String source, String title, String summary, long opens, LocalDate day,
                       String written, RecentArticle post) {
    }

    /** @param name "12월 30일" */
    public record Day(LocalDate date, String name) {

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
        return links.isEmpty();
    }

    /** The page of the day of the first link, where one goes on from day to day; {@code null} without links. */
    public String firstDay() {
        return links.isEmpty() ? null : pathOf(links.getFirst().day());
    }

    /** What the page has, for its description: the first titles. */
    public String titles() {
        return String.join(", ", links.stream().map(Item::title).filter(Objects::nonNull).limit(5).toList());
    }
}
