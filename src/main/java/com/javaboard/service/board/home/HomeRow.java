package com.javaboard.service.board.home;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * One line of the site setting {@code home.rows} ({@link HomeLayout}), one row of the home page: a {@link HomeLine}
 * alone is a box as wide as both columns, two with a {@code |} between are half boxes side by side. One half may be
 * left out ({@code free |}, {@code | free}).
 */
record HomeRow(boolean wide, List<HomeLine> left, List<HomeLine> right) {

    /** The line's meaning; empty when it is not one of these. */
    static Optional<HomeRow> of(String line) {
        var halves = line.split("\\|", -1);
        if (halves.length == 1) {
            return HomeLine.of(line).map(box -> new HomeRow(true, List.of(box), List.of()));
        }
        if (halves.length != 2 || halves[0].isBlank() && halves[1].isBlank()) {
            return Optional.empty();
        }
        return half(halves[0]).flatMap(left -> half(halves[1]).map(right -> new HomeRow(false, left, right)));
    }

    /** The box of a half (none for a blank one); empty when it is not understood. */
    private static Optional<List<HomeLine>> half(String text) {
        return text.isBlank() ? Optional.of(List.of()) : HomeLine.of(text.strip()).map(List::of);
    }

    /** A setting's rows; one that is not understood (put there past the settings screen) is left out. */
    static List<HomeRow> all(String value) {
        return SiteMenu.lines(value).stream().map(HomeRow::of).flatMap(Optional::stream).toList();
    }

    /** The setting as stored, one line each; empty when a line is not understood. */
    static Optional<String> checked(String value) {
        var rows = all(value);
        return rows.size() != SiteMenu.lines(value).size() ? Optional.empty()
                : Optional.of(rows.stream().map(HomeRow::text).collect(Collectors.joining("\n")));
    }

    Stream<HomeLine> boxes() {
        return Stream.concat(left.stream(), right.stream());
    }

    private String text() {
        return wide ? left.getFirst().text() : (text(left) + " | " + text(right)).strip();
    }

    private static String text(List<HomeLine> half) {
        return half.isEmpty() ? "" : half.getFirst().text();
    }
}
