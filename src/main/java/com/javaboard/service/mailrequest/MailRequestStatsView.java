package com.javaboard.service.mailrequest;

import java.time.LocalDate;
import java.util.List;

/**
 * The 메일 요청 통계 screen: the period and the chosen kind, the requests per day and kind, and the IPs and usernames that
 * asked most.
 */
public record MailRequestStatsView(LocalDate from, LocalDate to, String kind, List<MailRequestChoice> kinds, List<Day> days,
                                   List<Top> topIps, List<Top> topUsernames, int retentionMonths) {

    /** Requests and how many of them the mail server took. */
    public record Cell(long requests, long sent) {
    }

    /** One day, a cell per kind in the order of {@code kinds}, and the day's total. */
    public record Day(LocalDate date, List<Cell> cells, Cell total) {
    }

    /**
     * An IP or username (masked) that asked often, with one of its records ({@code row}) to find it by;
     * {@code requests - sent} were not sent.
     */
    public record Top(Long row, String value, long requests, long sent) {

        public long notSent() {
            return requests - sent;
        }
    }
}
