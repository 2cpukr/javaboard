package com.javaboard.service.mailrequest;

import java.time.LocalDate;
import java.util.List;

/**
 * What the 메일 요청 기록 screen looks for: the period, {@code result} ({@code problem}, {@code bounced}, {@code failed},
 * {@code all}), the kind, and the search by {@code field} ({@code domain}, {@code username}, {@code ip}, {@code email}).
 * {@code value} is as typed; {@code same}, records whose member, IP or address is meant, with {@code shown} for the box.
 * {@code url} is the list with all of that, for the page links.
 */
public record MailRequestsView(LocalDate from, LocalDate to, String result, String kind, String field, String value,
                               List<Long> same, String shown, String url, List<MailRequestChoice> results,
                               List<MailRequestChoice> kinds, List<MailRequestChoice> fields, int retentionMonths,
                               MailRequestFilter filter) {

    public boolean searching() {
        return !value.isEmpty() || !same.isEmpty();
    }

    /**
     * One request: when, kind, result (and why it failed), the domain of a mail that did not arrive ({@code blocked}:
     * members may not use it any more), the member's username
     * ({@code named}: masked, a button shows it) and the IP, masked unless this administrator opened them. {@code blockReason} is the note of a
     * block made from this row.
     */
    public record Row(Long id, String time, String kind, String result, String tone, String reason, String domain,
                      boolean blocked, String blockReason, String username, boolean named, String ip) {
    }
}
