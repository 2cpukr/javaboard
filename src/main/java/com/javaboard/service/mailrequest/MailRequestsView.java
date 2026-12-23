package com.javaboard.service.mailrequest;

import java.time.LocalDate;
import java.util.List;

/**
 * The 메일 요청 기록 screen: the period, the chosen kind and search ({@code field} {@code ip}, {@code username} or
 * {@code email}; empty for none; {@code value} as typed, or {@code same}, the record whose IP or member is meant, with
 * the masked value in {@code shown}), the requests per day and kind, the IPs and usernames that asked most (only without a
 * search), and the latest requests.
 */
public record MailRequestsView(LocalDate from, LocalDate to, String kind, String field, String value, Long same,
                               String shown,
                               List<Choice> kinds, List<String> kindLabels, List<Day> days, Cell total,
                               List<Count> results, List<Top> topIps, List<Top> topUsernames, List<Row> recent,
                               String notice, int retentionMonths) {

    public boolean searching() {
        return !field.isEmpty();
    }

    /** A kind to filter by: its parameter value and label. */
    public record Choice(String value, String label) {
    }

    /** Requests and how many of them the mail server took. */
    public record Cell(long requests, long sent) {
    }

    /** One day, a cell per kind in the order of {@code kindLabels}, and the day's total. */
    public record Day(LocalDate date, List<Cell> cells, Cell total) {
    }

    /** How many requests ended in one result. */
    public record Count(String result, long requests) {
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

    /** One request: when, kind, result (and why it failed), the member's username and the IP masked. */
    public record Row(Long id, String time, String kind, String result, String tone, String reason, String username, String ip) {
    }
}
