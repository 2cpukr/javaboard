package com.javaboard.domain.giveaway;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * A drawn ladder (사다리): {@code lanes} vertical lines and the rungs between neighbours, row by row from the top. A
 * rung at ({@code row}, {@code lane}) joins lane and lane + 1; two rungs never touch in one row. Going down a lane and
 * crossing every rung met ends at one result, and no two lanes end at the same one.
 */
public record Ladder(int lanes, List<Rung> rungs) {

    /** Rows of rungs: as many as the most lanes, which is what {@link #draw} needs to reach every order. */
    public static final int ROWS = 10;

    public record Rung(int row, int lane) {
    }

    /**
     * Draws a ladder on which every lane reaches every result equally often, since members choose their lanes: rungs
     * placed at random alone would mostly lead near where one starts. The result of each lane is shuffled first; the
     * rows to spare get random rungs, and the last {@code lanes} rows the rungs that sort the lanes to those results
     * (odd-even transposition: neighbours change places when they are the wrong way round, in turn from the first and
     * the second lane, which sorts n lanes in n rows).
     */
    public static Ladder draw(int lanes, RandomGenerator random) {
        // Where the lane now at each place has to end.
        var ends = new ArrayList<>(IntStream.range(0, lanes).boxed().toList());
        Collections.shuffle(ends, random);
        var rungs = new ArrayList<Rung>();
        int spare = ROWS - lanes;
        for (int row = 0; row < ROWS; row++) {
            for (int lane = row < spare ? 0 : row % 2; lane < lanes - 1; lane++) {
                if (row < spare ? random.nextBoolean() : ends.get(lane) > ends.get(lane + 1)) {
                    rungs.add(new Rung(row, lane));
                    Collections.swap(ends, lane, lane + 1);
                    lane++;
                } else if (row >= spare) {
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
