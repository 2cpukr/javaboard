package com.javaboard.domain.giveaway;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

/**
 * A drawn ladder (사다리): {@code lanes} vertical lines and the rungs between neighbours, row by row from the top. A
 * rung at ({@code row}, {@code lane}) joins lane and lane + 1; two rungs never touch in one row. Going down a lane and
 * crossing every rung met ends at one result, and no two lanes end at the same one.
 */
public record Ladder(int lanes, List<Rung> rungs) {

    /** Rows of rungs: enough to mix up to ten lanes. */
    public static final int ROWS = 10;

    public record Rung(int row, int lane) {
    }

    /** Draws a ladder: each place between neighbours gets a rung half the time, unless the left one has one. */
    public static Ladder draw(int lanes, RandomGenerator random) {
        var rungs = new ArrayList<Rung>();
        for (int row = 0; row < ROWS; row++) {
            for (int lane = 0; lane < lanes - 1; lane++) {
                if (random.nextBoolean()) {
                    rungs.add(new Rung(row, lane));
                    lane++;
                }
            }
        }
        return new Ladder(lanes, List.copyOf(rungs));
    }

    /** The result (0-based) a lane ends at. */
    public int follow(int lane) {
        var byRow = new int[ROWS][];
        for (int row = 0; row < ROWS; row++) {
            final int r = row;
            byRow[row] = rungs.stream().filter(rung -> rung.row() == r).mapToInt(Rung::lane).toArray();
        }
        int at = lane;
        for (int row = 0; row < ROWS; row++) {
            final int here = at;
            if (Arrays.stream(byRow[row]).anyMatch(left -> left == here)) {
                at++;
            } else if (Arrays.stream(byRow[row]).anyMatch(left -> left == here - 1)) {
                at--;
            }
        }
        return at;
    }

    /** The rungs as stored ({@code giveaways.ladder_rungs}): "row:lane" pairs joined by ";". */
    public String text() {
        return rungs.stream().map(rung -> rung.row() + ":" + rung.lane()).collect(Collectors.joining(";"));
    }

    public static Ladder parse(int lanes, String text) {
        var rungs = new ArrayList<Rung>();
        if (text != null && !text.isBlank()) {
            for (var pair : text.split(";")) {
                var parts = pair.split(":");
                rungs.add(new Rung(Integer.parseInt(parts[0]), Integer.parseInt(parts[1])));
            }
        }
        return new Ladder(lanes, List.copyOf(rungs));
    }
}
