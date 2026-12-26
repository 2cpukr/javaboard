package com.javaboard.service.board.home;

import com.javaboard.dto.banner.BannerHomePlace;

import java.util.ArrayList;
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
                : Optional.of(text(rows));
    }

    /** The rows as the setting holds them. */
    static String text(List<HomeRow> rows) {
        return rows.stream().map(HomeRow::text).collect(Collectors.joining("\n"));
    }

    /** Two halves side by side; null leaves one out. */
    static HomeRow halves(HomeLine left, HomeLine right) {
        return new HomeRow(false, Stream.ofNullable(left).toList(), Stream.ofNullable(right).toList());
    }

    /** These rows with {@code box} in a row of its own before the row {@code at}, and nowhere else. */
    static List<HomeRow> placed(List<HomeRow> rows, HomeLine box, int at, BannerHomePlace.Side side) {
        var placed = new ArrayList<HomeRow>();
        rows.subList(0, at).forEach(row -> row.without(box).ifPresent(placed::add));
        placed.add(switch (side) {
            case WIDE -> new HomeRow(true, List.of(box), List.of());
            case LEFT -> halves(box, null);
            case RIGHT -> halves(null, box);
        });
        rows.subList(at, rows.size()).forEach(row -> row.without(box).ifPresent(placed::add));
        return placed;
    }

    /** The row without that box; empty when nothing is left in it. */
    private Optional<HomeRow> without(HomeLine box) {
        var others = new HomeRow(wide, left.stream().filter(line -> !line.equals(box)).toList(),
                right.stream().filter(line -> !line.equals(box)).toList());
        return others.left.isEmpty() && others.right.isEmpty() ? Optional.empty() : Optional.of(others);
    }

    Stream<HomeLine> boxes() {
        return Stream.concat(left.stream(), right.stream());
    }

    private String text() {
        return wide ? left.getFirst().text() : (half(left) + " | " + half(right)).strip();
    }

    private static String half(List<HomeLine> box) {
        return box.isEmpty() ? "" : box.getFirst().text();
    }
}
