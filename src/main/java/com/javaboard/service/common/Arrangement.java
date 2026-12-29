package com.javaboard.service.common;

import com.javaboard.domain.common.GroupedItem;
import com.javaboard.domain.common.OrderedGroup;
import com.javaboard.dto.common.PlainText;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * How the items of a {@link GroupedLayout} are arranged, by names and keys only, so it can go to another site: the
 * groups in order with their items in order, and the items in no group. {@link ArrangementChanges} tells two apart.
 */
public record Arrangement(@NotNull List<@NotNull @Valid Group> groups, @NotNull List<String> ungrouped) {

    public record Group(@NotBlank @Size(max = OrderedGroup.NAME_MAX) @PlainText String name, @NotNull List<String> items) {
    }

    /** The arrangement of these items, which come in the order of their places. */
    static Arrangement of(List<? extends OrderedGroup> groups, Collection<? extends GroupedItem> ordered) {
        var byGroup = new HashMap<Long, List<String>>();
        for (var item : ordered) {
            byGroup.computeIfAbsent(item.getGroupId(), id -> new ArrayList<>()).add(item.itemKey());
        }
        return new Arrangement(groups.stream()
                .map(group -> new Group(group.getName(), byGroup.getOrDefault(group.getId(), List.of()))).toList(),
                byGroup.getOrDefault(null, List.of()));
    }

    /**
     * This arrangement for a site arranged as {@code now}: items that site does not have are left out, with groups that
     * held only such items. Its items not named here stay in their group, behind the one before them, and groups not
     * named here stay (last) only while such items are in them.
     */
    Arrangement fitting(Arrangement now) {
        var here = now.keys();
        var placed = new HashSet<String>();
        var target = new LinkedHashMap<String, List<String>>();
        var nowGroups = now.groups.stream().map(Group::name).collect(Collectors.toSet());
        for (var group : groups) {
            var items = present(group.items, here, placed);
            if (!items.isEmpty() || group.items.isEmpty() || nowGroups.contains(group.name)) {
                target.computeIfAbsent(group.name, name -> new ArrayList<>()).addAll(items);
            }
        }
        var top = present(ungrouped, here, placed);
        now.sections().forEach((name, items) -> {
            for (int at = 0; at < items.size(); at++) {
                if (placed.contains(items.get(at))) {
                    continue;
                }
                var into = name.isEmpty() ? top : target.computeIfAbsent(name, missing -> new ArrayList<>());
                into.add(at == 0 ? 0 : into.indexOf(items.get(at - 1)) + 1, items.get(at));
            }
        });
        return new Arrangement(target.entrySet().stream()
                .map(group -> new Group(group.getKey(), List.copyOf(group.getValue()))).toList(), List.copyOf(top));
    }

    private static List<String> present(List<String> items, Set<String> here, Set<String> placed) {
        return items.stream().filter(Objects::nonNull).filter(here::contains).filter(placed::add)
                .collect(Collectors.toCollection(ArrayList::new));
    }

    /** Every item named here. */
    public Set<String> keys() {
        return sections().values().stream().flatMap(List::stream).filter(Objects::nonNull).collect(Collectors.toSet());
    }

    /** The items by group name, those in no group under "" (no group can be named so). */
    Map<String, List<String>> sections() {
        var sections = new LinkedHashMap<String, List<String>>();
        sections.put("", ungrouped);
        groups.forEach(group -> sections.put(group.name, group.items));
        return sections;
    }
}
