package com.javaboard.service.board.home;

import com.javaboard.domain.banner.BannerScreen;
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
     * These rows with the banner group also in a row of its own at each place {@code added} (before the row it names, their
     * number for the end) and no longer in those {@code removed} (its own places among these rows), each on its screen.
     */
    static List<HomeRow> changed(List<HomeRow> rows, String group, List<Place> added, List<Place> removed) {
        var changed = new ArrayList<HomeRow>();
        for (int at = 0; at <= rows.size(); at++) {
            int row = at;
            added.stream().filter(place -> place.row() == row)
                    .forEach(place -> changed.add(alone(HomeLine.banner(group, place.screen()), place.side())));
            if (at < rows.size()) {
                changed.add(removed.stream().filter(place -> place.row() == row).reduce(rows.get(at),
                        (left, place) -> left.without(group, place), (one, other) -> other));
            }
        }
        return together(keeping(changed, line -> true));
    }

    /** These rows with a banner group's place on computers and the same one right by it on phones written as one. */
    private static List<HomeRow> together(List<HomeRow> rows) {
        var together = new ArrayList<HomeRow>();
        for (var row : rows) {
            var both = together.isEmpty() ? Optional.<HomeRow>empty() : together.getLast().with(row);
            both.ifPresent(one -> together.removeLast());
            together.add(both.orElse(row));
        }
        return together;
    }

    /** This row and {@code next} as one, when each is the same banner group's alone, in the same place, on another screen. */
    private Optional<HomeRow> with(HomeRow next) {
        if (boxes().count() != 1 || next.boxes().count() != 1 || side() != next.side()) {
            return Optional.empty();
        }
        var mine = boxes().findFirst().orElseThrow();
        var other = next.boxes().findFirst().orElseThrow();
        return mine.screen() != null && other.screen() != null && mine.screen() != other.screen() && mine.banner(other.code())
                ? Optional.of(alone(HomeLine.banner(mine.code(), null), side())) : Optional.empty();
    }

    /** Where the row's only box is. */
    private Side side() {
        return wide ? Side.WIDE : right.isEmpty() ? Side.LEFT : Side.RIGHT;
    }

    private static HomeRow alone(HomeLine box, Side side) {
        return switch (side) {
            case WIDE -> new HomeRow(true, List.of(box), List.of());
            case LEFT -> halves(box, null);
            case RIGHT -> halves(null, box);
        };
    }

    private HomeRow without(String group, Place place) {
        return new HomeRow(wide, place.side() == (wide ? Side.WIDE : Side.LEFT) ? off(left, group, place.screen()) : left,
                place.side() == Side.RIGHT ? off(right, group, place.screen()) : right);
    }

    private static List<HomeLine> off(List<HomeLine> half, String group, BannerScreen screen) {
        return half.stream().flatMap(line -> line.banner(group) ? line.off(screen).stream() : Stream.of(line)).toList();
    }

    /** These rows without the banner group on {@code screen}. */
    static List<HomeRow> without(List<HomeRow> rows, String group, BannerScreen screen) {
        return keeping(rows.stream().map(row -> new HomeRow(row.wide, off(row.left, group, screen),
                off(row.right, group, screen))).toList(), line -> true);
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
