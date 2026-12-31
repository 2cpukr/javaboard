package com.javaboard.service.common;

import com.javaboard.domain.common.GroupedItem;
import com.javaboard.domain.common.OrderedGroup;
import com.javaboard.dto.common.GroupRequest;
import com.javaboard.dto.common.PlaceRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.common.OrderedGroupRepository;
import org.springframework.http.HttpStatus;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The rules of an admin screen arranged in groups (settings, admin menus): groups are made last, renamed (a name is
 * required and unique), moved and deleted (their items go last in no group); items are moved one place in
 * their group, or put in a group in front of another item or last. A feature makes one with its group table, how to make a group and how to list
 * the items of a group in order ({@code null} = no group), and keeps transactions and auditing itself. Methods that
 * change something return whether anything changed, so a move that is not possible is not audited.
 */
public final class GroupedLayout<G extends OrderedGroup, T extends GroupedItem> {

    private final OrderedGroupRepository<G> groups;
    private final BiFunction<String, Integer, G> newGroup;
    private final Function<Long, List<T>> itemsIn;

    public GroupedLayout(OrderedGroupRepository<G> groups, BiFunction<String, Integer, G> newGroup,
                         Function<Long, List<T>> itemsIn) {
        this.groups = groups;
        this.newGroup = newGroup;
        this.itemsIn = itemsIn;
    }

    public List<G> groups() {
        return groups.findAllByOrderBySortOrderAscIdAsc();
    }

    public List<T> itemsIn(Long groupId) {
        return itemsIn.apply(groupId);
    }

    /** The group; 404 when there is none. */
    public G group(Long id) {
        return groups.findById(id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "그룹을 찾을 수 없습니다."));
    }

    /** The group with this name, made last when there is none. */
    public G groupNamed(String name) {
        return groups.findByName(name).orElseGet(() -> groups.save(newGroup.apply(name,
                groups().stream().mapToInt(OrderedGroup::getSortOrder).max().orElse(-1) + 1)));
    }

    /** Puts the item last in the group ({@code null} = no group). */
    public void placeAtEnd(T item, Long groupId) {
        int last = itemsIn(groupId).stream().filter(other -> other != item)
                .mapToInt(GroupedItem::getSortOrder).max().orElse(-1);
        item.placeIn(groupId, last + 1);
    }

    /** Puts the item in the group right behind the item {@code key}, or last when that one is not there. */
    public void placeBehind(T item, Long groupId, String key) {
        var items = new ArrayList<>(itemsIn(groupId));
        items.remove(item);
        var keys = items.stream().map(GroupedItem::itemKey).toList();
        items.add(keys.contains(key) ? keys.indexOf(key) + 1 : items.size(), item);
        for (int index = 0; index < items.size(); index++) {
            items.get(index).placeIn(groupId, index);
        }
    }

    /**
     * Moves the item one place ({@code direction}), or else into {@code groupId} (404 for an unknown group) in front of
     * the item {@code before} (409 when that one is not in the group any more), or last without it.
     */
    public boolean place(T item, PlaceRequest request) {
        if (request.direction() != null) {
            return request.direction().move(itemsIn(item.getGroupId()), item, GroupedItem::moveTo);
        }
        Long groupId = request.groupId() == null ? null : group(request.groupId()).getId();
        var before = itemsIn(groupId);
        var after = new ArrayList<>(before);
        after.remove(item);
        after.add(request.before() == null ? after.size() : indexOf(after, request.before()), item);
        if (after.equals(before)) {
            return false;
        }
        for (int index = 0; index < after.size(); index++) {
            after.get(index).placeIn(groupId, index);
        }
        return true;
    }

    private int indexOf(List<T> items, String key) {
        for (int index = 0; index < items.size(); index++) {
            if (items.get(index).itemKey().equals(key)) {
                return index;
            }
        }
        throw new BusinessException(HttpStatus.CONFLICT, "그 사이 배치가 바뀌었습니다. 새로고침한 뒤 다시 옮기세요.");
    }

    /** Makes a group last; the name is required (400) and must be free (409). */
    public G createGroup(GroupRequest request) {
        return groupNamed(requireName(request, null));
    }

    /** Moves the group one place ({@code direction}) or to a place ({@code position}, 0 = first), or renames it ({@code name}). */
    public boolean updateGroup(G group, GroupRequest request) {
        if (request.direction() != null) {
            return request.direction().move(groups(), group, OrderedGroup::moveTo);
        }
        if (request.position() != null) {
            var before = groups();
            var after = new ArrayList<>(before);
            after.remove(group);
            after.add(Math.min(request.position(), after.size()), group);
            for (int index = 0; index < after.size(); index++) {
                after.get(index).moveTo(index);
            }
            return !after.equals(before);
        }
        var name = requireName(request, group);
        if (name.equals(group.getName())) {
            return false;
        }
        group.rename(name);
        return true;
    }

    /** Deletes the group; its items go last in no group, in their order. */
    public void deleteGroup(G group) {
        for (var item : itemsIn(group.getId())) {
            placeAtEnd(item, null);
        }
        groups.delete(group);
    }

    /** Deletes every group, for a screen starting over (its items must be gone from them first). */
    public void deleteAllGroups() {
        groups.deleteAllInBatch();
    }

    /** How these items, given in the order of their places, are arranged now. */
    public Arrangement arrangement(List<T> ordered) {
        return Arrangement.of(groups(), ordered);
    }

    /**
     * What arranging these items like {@code wanted} (it may come from another site) would change; {@code labels} names
     * an item to administrators.
     */
    public Rearrangement rearrangement(Arrangement wanted, List<T> ordered, Function<String, String> labels) {
        var now = arrangement(ordered);
        var target = wanted.fitting(now);
        return new Rearrangement(target, ArrangementChanges.between(now, target, labels));
    }

    /** An arrangement that fits the site ({@link #arrange}) and what it changes there. */
    public record Rearrangement(Arrangement target, List<ArrangementChanges.Change> changes) {
    }

    /**
     * Arranges the items as {@code target} says, which names each of them once ({@link Arrangement#fitting}): its groups
     * are made where missing and put in its order, the others deleted.
     */
    public void arrange(Arrangement target, List<T> items) {
        var byKey = items.stream().collect(Collectors.toMap(GroupedItem::itemKey, Function.identity()));
        var others = new LinkedHashMap<String, G>();
        groups().forEach(group -> others.put(group.getName(), group));
        int order = 0;
        for (var wanted : target.groups()) {
            var present = others.remove(wanted.name());
            var group = present != null ? present : groups.save(newGroup.apply(wanted.name(), order));
            group.moveTo(order++);
            placeAll(wanted.items(), byKey, group.getId());
        }
        placeAll(target.ungrouped(), byKey, null);
        others.values().forEach(this::deleteGroup);
    }

    private void placeAll(List<String> keys, Map<String, T> byKey, Long groupId) {
        for (int index = 0; index < keys.size(); index++) {
            byKey.get(keys.get(index)).placeIn(groupId, index);
        }
    }

    private String requireName(GroupRequest request, G current) {
        if (request.name() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "name", "그룹 이름을 입력하세요.");
        }
        if (groups.findByName(request.name()).filter(other -> other != current).isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT, "name", "이미 사용 중인 그룹 이름입니다.");
        }
        return request.name();
    }
}
