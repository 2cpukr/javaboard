package com.javaboard.service.addressview;

import java.util.List;

/**
 * "IP 모아 보기": what one IP address left in the records the administrator may see, for deciding whether to block it.
 *
 * @param from        the row it was opened from ({@code <log>:<id>}), which stands for the address in links
 * @param menu        the menu of that row, shown as the open one; {@code menuLabel} names it and {@code back} is its page
 * @param ip          the address as this administrator may see it ({@code masked}: "203.0.113.*")
 * @param canOpen     whether "개인정보 보기" may be asked for
 * @param sender      what sends its requests; {@code null} when nothing says so. {@code caution}: what to think of that
 * @param robot       the name of a robot that a bot block fits better; {@code null} for none, empty for one without a name
 * @param first       when it was first seen; {@code null} with nothing recorded, like {@code last}
 * @param members     how many members its rows belong to; {@code null} when that cannot be told (no permission)
 * @param hold        whether throttling holds it off now; {@code null} when not
 */
public record AddressOverview(String from, String menu, String menuLabel, String back, String ip, boolean masked,
                              boolean canOpen, String sender, String caution, List<Agent> agents, String robot,
                              String first, String last, Integer members, Hold hold,
                              boolean blocked, boolean isProtected, List<Line> lines, List<Path> paths) {

    /** Throttled now, until {@code until}; {@code signInOnly}: only its sign-ins. */
    public record Hold(boolean signInOnly, String until) {
    }

    /** A User-Agent as it was sent, and in which records. */
    public record Agent(String text, String where) {
    }

    /** One kind of record. {@code link} goes to the screen {@code menuLabel}. */
    public record Line(String place, long count, String last, String summary, String link, String menuLabel) {
    }

    /** {@code times} is {@code null} when only some of the requests are known. */
    public record Path(String path, Long times, String where) {
    }
}
