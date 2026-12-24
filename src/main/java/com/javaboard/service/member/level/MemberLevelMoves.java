package com.javaboard.service.member.level;

import com.javaboard.exception.BusinessException;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.service.member.level.MemberLevelUsage.Moved;
import com.javaboard.service.member.level.MemberLevelUsage.Use;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Everything that uses the levels lowering the highest level takes away ({@link MemberLevelUsage} beans), and moving
 * it to the levels the administrator picked. Each use needs MANAGE on the menu it belongs to, so the level screen
 * gives no way around the other menus' permissions.
 */
@Component
class MemberLevelMoves {

    /** Moves listed in the audit detail; more are counted. */
    private static final int AUDITED_MOVES = 30;

    private final List<MemberLevelUsage> usages;
    private final AdminMenuAccess menus;

    MemberLevelMoves(List<MemberLevelUsage> usages, AdminMenuAccess menus) {
        this.usages = usages;
        this.menus = menus;
    }

    /** What uses a level above {@code highest}, members first; 403 when the administrator may not change one of them. */
    List<Use> above(int highest) {
        var uses = usages.stream().flatMap(usage -> usage.above(highest).stream())
                .sorted(Comparator.comparing(use -> use.members() == 0)).toList();
        requireMenus(uses);
        return uses;
    }

    /** What was moved: the audit detail to add, and what undoing needs. */
    record Result(String auditDetail, List<Moved> moved) {
    }

    /** Moves every use above {@code highest} to its level in {@code picked}. */
    Result move(int highest, Map<String, Integer> picked) {
        var byUsage = new LinkedHashMap<MemberLevelUsage, List<Use>>();
        usages.forEach(usage -> byUsage.put(usage, usage.above(highest)));
        var moved = byUsage.values().stream().flatMap(List::stream).toList();
        requireMenus(moved);
        requirePicked(moved, highest, picked);
        var done = new ArrayList<Moved>();
        byUsage.forEach((usage, uses) -> {
            if (!uses.isEmpty()) {
                done.addAll(usage.move(uses, uses.stream().collect(Collectors.toMap(Use::key, use -> picked.get(use.key())))));
            }
        });
        if (moved.isEmpty()) {
            return new Result("", done);
        }
        return new Result(",moves=" + moved.stream().limit(AUDITED_MOVES)
                .map(use -> use.key() + "@" + use.level() + ">" + picked.get(use.key())).collect(Collectors.joining(";"))
                + (moved.size() > AUDITED_MOVES ? ";…(+" + (moved.size() - AUDITED_MOVES) + ")" : ""), done);
    }

    /** Those of {@code moved} that are still as they were left. */
    List<Moved> undoable(List<Moved> moved) {
        return usages.stream().flatMap(usage -> usage.undoable(moved).stream()).toList();
    }

    /** Takes back every one of {@code moved} still as it was left; returns how many. */
    int undo(List<Moved> moved) {
        int undone = 0;
        for (var usage : usages) {
            var own = usage.undoable(moved);
            usage.undo(own);
            undone += own.size();
        }
        return undone;
    }

    private static void requirePicked(List<Use> uses, int highest, Map<String, Integer> picked) {
        var left = uses.stream().filter(use -> picked.get(use.key()) == null).map(Use::label).toList();
        if (!left.isEmpty()) {
            throw new BusinessException(HttpStatus.CONFLICT, "highest", "레벨 " + (highest + 1)
                    + " 이상을 쓰는 곳이 있습니다. 옮길 레벨을 고르세요: " + String.join(", ", left));
        }
        if (uses.stream().map(use -> picked.get(use.key())).anyMatch(to -> to < MemberLevels.NEW_MEMBER || to > highest)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "highest",
                    "옮길 레벨은 " + MemberLevels.NEW_MEMBER + "~" + highest + " 사이여야 합니다.");
        }
    }

    private void requireMenus(List<Use> uses) {
        requireMenus(uses, Use::menu, Use::label);
    }

    /** 403 unless the administrator may change the menu each thing belongs to. */
    <T> void requireMenus(List<T> things, Function<T, String> menu, Function<T, String> label) {
        var refused = things.stream().filter(thing -> !menus.canManage(menu.apply(thing))).map(label).toList();
        if (!refused.isEmpty()) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "highest",
                    "바꿀 권한이 없는 곳이 있습니다. 최고 관리자에게 부탁하세요: " + String.join(", ", refused));
        }
    }
}
