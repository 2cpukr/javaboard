package com.javaboard.service.board.home;

import com.javaboard.dto.banner.BannerHomePlaces.Place;
import com.javaboard.dto.banner.BannerHomePlaces.Side;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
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

    /**
     * These rows with {@code box} also in a row of its own at each place {@code added} (before the row it names; after
     * the last one past the end) and no longer in those {@code removed} (its own places among these rows).
     */
    static List<HomeRow> changed(List<HomeRow> rows, HomeLine box, List<Place> added, List<Place> removed) {
        var changed = new ArrayList<HomeRow>();
        for (int at = 0; at <= rows.size(); at++) {
            int row = at;
            added.stream().filter(place -> Math.min(place.row(), rows.size()) == row)
                    .forEach(place -> changed.add(alone(box, place.side())));
            if (at < rows.size()) {
                changed.add(rows.get(at).without(box, removed.stream().filter(place -> place.row() == row).map(Place::side).toList()));
            }
        }
        return keeping(changed, line -> true);
    }

    private static HomeRow alone(HomeLine box, Side side) {
        return switch (side) {
            case WIDE -> new HomeRow(true, List.of(box), List.of());
            case LEFT -> halves(box, null);
            case RIGHT -> halves(null, box);
        };
    }

    private HomeRow without(HomeLine box, List<Side> sides) {
        return new HomeRow(wide, sides.contains(wide ? Side.WIDE : Side.LEFT) ? others(left, box) : left,
                sides.contains(Side.RIGHT) ? others(right, box) : right);
    }

    private static List<HomeLine> others(List<HomeLine> half, HomeLine box) {
        return half.stream().filter(line -> !line.equals(box)).toList();
    }

    /** These rows without {@code box}. */
    static List<HomeRow> without(List<HomeRow> rows, HomeLine box) {
        return keeping(rows, line -> !line.equals(box));
    }

    /** These rows with only the boxes {@code kept}; a row nothing is left in goes. */
    static List<HomeRow> keeping(List<HomeRow> rows, Predicate<HomeLine> kept) {
        return rows.stream().map(row -> new HomeRow(row.wide, row.left.stream().filter(kept).toList(),
                row.right.stream().filter(kept).toList())).filter(row -> row.boxes().findAny().isPresent()).toList();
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
