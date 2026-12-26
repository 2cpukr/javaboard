package com.javaboard.service.address;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * What one IP address left in one kind of record, for "IP 모아 보기" ({@code service/addressview}). A module with records
 * that show an address adds one of these beans (ordered by {@code @Order}, as the screen lists them) and links its
 * addresses there ({@code admin/personal-info :: ip}).
 */
public interface AddressTrail {

    /** What the rows of the record are called in links and in the audit log: {@code <log>:<row id>}. */
    String log();

    /** The admin menu that shows the record; only who may open it sees this. */
    String menu();

    /** The address of row {@code id}, empty when there is none. */
    Optional<String> address(long id);

    /** What {@code address} did since then, one part for each line of the screen. */
    List<Part> parts(String address, Instant since);

    /**
     * One line, and what it adds to the rest of the screen.
     *
     * @param place   the record's name on the screen ("없는 주소 (404)")
     * @param summary what it did, or that it did nothing
     * @param link    the record's screen for this address, without the address in it; {@code null} for none
     * @param agents  the User-Agents of its rows, most first
     * @param paths   the paths it asked for, most first
     * @param members whose rows they are
     */
    record Part(String place, long count, Instant first, Instant last, String summary, String link, List<Seen> agents,
                List<Seen> paths, Set<Long> members) {

        public Part {
            agents = List.copyOf(agents);
            paths = List.copyOf(paths);
            members = Set.copyOf(members);
        }

        /** Nothing recorded: {@code summary} says of what. */
        public static Part none(String place, String summary) {
            return new Part(place, 0, null, null, summary, null, List.of(), List.of(), Set.of());
        }
    }

    /** A User-Agent or a path, and how many times it came; {@code times} is {@code null} when that was not counted. */
    record Seen(String value, Long times) {
    }
}
