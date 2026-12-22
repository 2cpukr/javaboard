package com.javaboard.service.policy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Carries a typo fix in the official text over to the draft (사용자 결정 2026-12-22), so the next publication does not
 * bring the typo back: the lines the fix changed are found by comparing the text before and after, and each changed
 * run of lines is replaced in the draft when the draft holds it exactly once. A run the draft changed or holds twice
 * is left for the administrator (counted as missed).
 */
final class PolicyTypoPatch {

    /** Above this many line pairs the changed middle is taken as one run instead of being compared line by line. */
    private static final long MAX_CELLS = 4_000_000L;

    /** The draft after the fix, and how many changed runs were carried over or not found. */
    record Result(String draft, int fixed, int missed) {
    }

    private record Hunk(List<String> before, List<String> after) {
    }

    private PolicyTypoPatch() {
    }

    static Result apply(String before, String after, String draft) {
        if (draft.equals(before)) {
            return new Result(after, hunks(lines(before), lines(after)).size(), 0);
        }
        var text = draft;
        int fixed = 0;
        int missed = 0;
        for (var hunk : hunks(lines(before), lines(after))) {
            var from = String.join("\n", hunk.before());
            int at = hunk.before().isEmpty() ? -1 : text.indexOf(from);
            if (at < 0 || text.indexOf(from, at + 1) >= 0) {
                missed++;
                continue;
            }
            text = text.substring(0, at) + String.join("\n", hunk.after()) + text.substring(at + from.length());
            fixed++;
        }
        return new Result(text, fixed, missed);
    }

    private static List<String> lines(String text) {
        return Arrays.asList(text.split("\n", -1));
    }

    /** The runs of lines that differ, in order (a line-by-line longest common subsequence after the common ends). */
    private static List<Hunk> hunks(List<String> a, List<String> b) {
        int start = 0;
        while (start < a.size() && start < b.size() && a.get(start).equals(b.get(start))) {
            start++;
        }
        int endA = a.size();
        int endB = b.size();
        while (endA > start && endB > start && a.get(endA - 1).equals(b.get(endB - 1))) {
            endA--;
            endB--;
        }
        var x = a.subList(start, endA);
        var y = b.subList(start, endB);
        var hunks = new ArrayList<Hunk>();
        if (x.isEmpty() && y.isEmpty()) {
            return hunks;
        }
        if ((long) x.size() * y.size() > MAX_CELLS) {
            hunks.add(new Hunk(x, y));
            return hunks;
        }
        int[][] common = new int[x.size() + 1][y.size() + 1];
        for (int i = x.size() - 1; i >= 0; i--) {
            for (int j = y.size() - 1; j >= 0; j--) {
                common[i][j] = x.get(i).equals(y.get(j)) ? common[i + 1][j + 1] + 1
                        : Math.max(common[i + 1][j], common[i][j + 1]);
            }
        }
        int i = 0;
        int j = 0;
        var removed = new ArrayList<String>();
        var added = new ArrayList<String>();
        while (i < x.size() || j < y.size()) {
            if (i < x.size() && j < y.size() && x.get(i).equals(y.get(j))) {
                flush(hunks, removed, added);
                i++;
                j++;
            } else if (j < y.size() && (i == x.size() || common[i][j + 1] >= common[i + 1][j])) {
                added.add(y.get(j++));
            } else {
                removed.add(x.get(i++));
            }
        }
        flush(hunks, removed, added);
        return hunks;
    }

    private static void flush(List<Hunk> hunks, List<String> removed, List<String> added) {
        if (!removed.isEmpty() || !added.isEmpty()) {
            hunks.add(new Hunk(List.copyOf(removed), List.copyOf(added)));
            removed.clear();
            added.clear();
        }
    }
}
