package com.javaboard.service.common;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * What administrators are told an {@link Arrangement} would change: groups renamed, new, gone and moved, items that go
 * to another group, and groups whose items change order. Only what really moves is named: one group put first is one
 * change, not one for each group behind it.
 */
public final class ArrangementChanges {

    public static final String UNGROUPED = "미분류";

    /** One change: {@code name} from {@code now} ({@code null}: nothing to show) to {@code value}. */
    public record Change(String name, String now, String value) {
    }

    private final Map<String, List<String>> now;
    private final Map<String, List<String>> then;
    /** The names groups get, by their name now. */
    private final Map<String, String> renamed = new HashMap<>();
    private final List<Change> changes = new ArrayList<>();

    private ArrangementChanges(Arrangement now, Arrangement then) {
        this.now = now.sections();
        this.then = then.sections();
    }

    static List<Change> between(Arrangement now, Arrangement then, Function<String, String> labels) {
        if (now.equals(then)) {
            return List.of();
        }
        var difference = new ArrangementChanges(now, then);
        difference.findRenamed();
        difference.groups();
        difference.items(labels);
        return List.copyOf(difference.changes);
    }

    /** A group that goes while most of its items come together in a new one was renamed. */
    private void findRenamed() {
        for (var gone : now.keySet()) {
            if (then.containsKey(gone)) {
                continue;
            }
            for (var added : then.keySet()) {
                if (now.containsKey(added) || renamed.containsValue(added)) {
                    continue;
                }
                var both = new HashSet<>(now.get(gone));
                both.retainAll(then.get(added));
                if (both.size() * 2 > now.get(gone).size() && both.size() * 2 > then.get(added).size()) {
                    renamed.put(gone, added);
                    changes.add(new Change("그룹 이름", gone, added));
                    break;
                }
            }
        }
    }

    private String nameThen(String group) {
        return renamed.getOrDefault(group, group);
    }

    private void groups() {
        var before = now.keySet().stream().map(this::nameThen).toList();
        var after = List.copyOf(then.keySet());
        after.stream().filter(name -> !before.contains(name)).forEach(name -> changes.add(new Change("새 그룹", null, name)));
        before.stream().filter(name -> !after.contains(name)).forEach(name -> changes.add(new Change("없어지는 그룹", null, name)));
        // "" is the first of both, so a place counted from 0 is the group's number.
        for (var name : moved(before, after)) {
            changes.add(new Change(name, before.indexOf(name) + "번째", after.indexOf(name) + "번째"));
        }
    }

    private void items(Function<String, String> labels) {
        var groupThen = new HashMap<String, String>();
        then.forEach((group, items) -> items.forEach(item -> groupThen.put(item, group)));
        now.forEach((group, items) -> items.forEach(item -> {
            var to = groupThen.get(item);
            if (!to.equals(nameThen(group))) {
                changes.add(new Change(labels.apply(item), shown(group), shown(to)));
            }
        }));
        now.forEach((group, items) -> {
            if (!moved(items, then.getOrDefault(nameThen(group), List.of())).isEmpty()) {
                changes.add(new Change(shown(nameThen(group)), null, "안의 순서"));
            }
        });
    }

    private static String shown(String group) {
        return group.isEmpty() ? UNGROUPED : group;
    }

    /** The fewest names in both lists that have to move to get from one order to the other. */
    private static Set<String> moved(List<String> before, List<String> after) {
        var from = before.stream().filter(after::contains).toList();
        var to = after.stream().filter(before::contains).toList();
        var kept = new HashSet<>(longestCommonOrder(from, to));
        var moved = new LinkedHashSet<>(to);
        moved.removeAll(kept);
        return moved;
    }

    private static List<String> longestCommonOrder(List<String> from, List<String> to) {
        List<String> longest = List.of();
        var endingAt = new ArrayList<List<String>>();
        for (int at = 0; at < to.size(); at++) {
            List<String> best = List.of();
            for (int earlier = 0; earlier < at; earlier++) {
                var candidate = endingAt.get(earlier);
                if (candidate.size() > best.size() && from.indexOf(to.get(earlier)) < from.indexOf(to.get(at))) {
                    best = candidate;
                }
            }
            var kept = new ArrayList<>(best);
            kept.add(to.get(at));
            endingAt.add(kept);
            if (kept.size() > longest.size()) {
                longest = kept;
            }
        }
        return longest;
    }
}
