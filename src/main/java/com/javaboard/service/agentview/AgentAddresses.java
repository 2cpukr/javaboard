package com.javaboard.service.agentview;

import java.util.List;

/**
 * Where one User-Agent came from over the last days, for "User-Agent로 IP 보기". No address is whole unless the
 * administrator opened it.
 *
 * @param sender     who sent it ("로봇 (챗GPT봇)")
 * @param trust      what to think of that name; {@code null} for a browser
 * @param requests   its requests of every day, also from before the addresses were counted
 * @param counted    how many of them {@code addresses} are the addresses of
 * @param share      whether most came from one place; {@code null} when not
 * @param rule       the bot rule that blocks it; {@code null} for none
 * @param heldOff    how many of its addresses throttling holds off now; {@code null} when that may not be looked at
 * @param advice     what to think of before blocking it; {@code null} for nothing
 * @param ranges     its addresses by their masked form, most requests first
 * @param max        the most requests of a range
 * @param more       it has more addresses than {@code ranges} show
 */
public record AgentAddresses(String userAgent, String sender, String trust, long requests, long blocked,
                             long counted, long addresses, String share, String rule, Long heldOff, String advice,
                             List<Range> ranges, long max, boolean more) {

    /** @param throttled how often its addresses went over a request limit; {@code null} when that may not be looked at */
    public record Range(String label, long requests, String percent, long blocked, Long throttled, String last,
                        List<Address> addresses) {
    }

    /** One address, {@code id} its row in the record {@code agent-ips}. */
    public record Address(long id, String ip, boolean masked, long requests, long blocked, Long throttled, String last) {
    }
}
