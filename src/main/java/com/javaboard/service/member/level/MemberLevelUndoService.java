package com.javaboard.service.member.level;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.MemberLevel;
import com.javaboard.domain.member.MemberLevelChange;
import com.javaboard.domain.member.MemberLevelChange.Kind;
import com.javaboard.domain.member.MemberLevelChangeItem;
import com.javaboard.dto.member.level.LevelChangeView;
import com.javaboard.dto.member.level.LevelUndoView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.MemberLevelBeforeRepository;
import com.javaboard.repository.member.MemberLevelRepository;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.member.level.MemberLevelUsage.Moved;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Taking back the latest change of many members' levels ({@link MemberLevelHistory}): a bulk change, or a lowered
 * highest level with the levels, permission rules, mailings and settings it changed. Whatever was changed on its own
 * since stays as it is. Needs MANAGE on the same menus as the change. Audited in the same transaction.
 */
@Service
public class MemberLevelUndoService {

    private final MemberLevelHistory history;
    private final MemberLevelMoves moves;
    private final MemberLevelRepository levels;
    private final MemberLevelBeforeRepository before;
    private final MemberDisplayNames names;
    private final CurrentAdmin currentAdmin;
    private final AuditRecorder auditRecorder;
    private final ApplicationEventPublisher events;

    public MemberLevelUndoService(MemberLevelHistory history, MemberLevelMoves moves, MemberLevelRepository levels,
                                  MemberLevelBeforeRepository before, MemberDisplayNames names, CurrentAdmin currentAdmin,
                                  AuditRecorder auditRecorder, ApplicationEventPublisher events) {
        this.history = history;
        this.moves = moves;
        this.levels = levels;
        this.before = before;
        this.names = names;
        this.currentAdmin = currentAdmin;
        this.auditRecorder = auditRecorder;
        this.events = events;
    }

    /** The latest change when it is of this kind and can still be undone; {@code null} otherwise. */
    @Transactional(readOnly = true)
    public LevelChangeView latest(Kind kind) {
        return history.latest(kind).map(change -> new LevelChangeView(change.getId(), change.getFromLevel(),
                change.getToLevel(), change.getMembers(), change.getCreatedAt(),
                Optional.ofNullable(names.known(change.getChangedBy())).orElse(MemberDisplayNames.ADMINISTRATOR))).orElse(null);
    }

    /** What undoing the change would do now, and what it leaves alone. */
    @Transactional(readOnly = true)
    public LevelUndoView preview(Kind kind, long changeId) {
        currentAdmin.require();
        var change = require(kind, changeId);
        int highest = (int) levels.count();
        long members = before.countMovable();
        var restored = new ArrayList<String>();
        var left = new ArrayList<String>();
        if (members < change.getMembers()) {
            left.add("회원 " + (change.getMembers() - members) + "명");
        }
        var removed = history.removedLevels();
        var returning = removed.stream().filter(level -> comesBack(level, highest)).toList();
        if (!returning.isEmpty()) {
            restored.add(numbers(returning) + "의 이름과 아이콘");
        }
        removed.stream().filter(level -> !returning.contains(level))
                .forEach(level -> left.add("레벨 " + level.getFromLevel() + "의 이름과 아이콘"));
        if (kind == Kind.HIGHEST && members > 0) {
            restored.add("회원 " + members + "명의 원래 레벨");
        }
        var moved = history.moved();
        var undoable = moves.undoable(moved);
        undoable.forEach(one -> restored.add(one.label()));
        moved.stream().filter(one -> !undoable.contains(one)).forEach(one -> left.add(one.label()));
        return new LevelUndoView(change.getId(), highest, Math.max(highest, change.getFromLevel()), change.getToLevel(),
                members, restored, left);
    }

    /** Takes the change back; 409 when it is not the latest one any more. */
    @Transactional
    public void undo(Kind kind, long changeId) {
        currentAdmin.require();
        history.hold();
        var change = require(kind, changeId);
        var moved = moves.undoable(history.moved());
        requireMenus(moved);
        if (kind == Kind.HIGHEST) {
            bringLevelsBack();
        }
        int undone = moves.undo(moved);
        before.endFinishedWaits(MemberLevels.NEW_MEMBER);
        int members = before.moveBack(Instant.now());
        var detail = "from=" + change.getToLevel() + ",to=" + change.getFromLevel() + ",count=" + members
                + ",left=" + (change.getMembers() - members);
        if (kind == Kind.BULK) {
            auditRecorder.recordAdminAction(AuditAction.MEMBER_LEVEL_BULK_UNDO, String.valueOf(change.getFromLevel()), detail);
        } else {
            auditRecorder.recordAdminAction(AuditAction.LEVEL_HIGHEST_UNDO, String.valueOf(change.getFromLevel()),
                    detail + ",others=" + undone);
            events.publishEvent(new MemberLevelsChangedEvent());
        }
        history.forget();
    }

    private MemberLevelChange require(Kind kind, long changeId) {
        return history.latest(kind).filter(change -> change.getId() == changeId).orElseThrow(() -> new BusinessException(
                HttpStatus.CONFLICT, "되돌릴 수 없습니다. 이미 되돌렸거나 그 뒤에 레벨을 또 바꿨습니다. 화면을 새로고침하세요."));
    }

    private void requireMenus(List<Moved> moved) {
        var things = new ArrayList<>(moved);
        if (before.countMovable() > 0) {
            things.add(new Moved("", MembersAtLevels.MENU, "회원", 0, 0, null));
        }
        moves.requireMenus(things, Moved::menu, Moved::label);
    }

    /** Adds the removed levels again, with their old names and icons where nobody set new ones. */
    private void bringLevelsBack() {
        int highest = (int) levels.count();
        for (var item : history.removedLevels()) {
            if (comesBack(item, highest)) {
                var level = levels.findById(item.getFromLevel())
                        .orElseGet(() -> new MemberLevel(item.getFromLevel(), item.getLabel()));
                level.change(item.getLabel(), item.getState());
                levels.save(level);
            }
        }
    }

    /** A removed level comes back unless it was added again since and given a name or an icon. */
    private boolean comesBack(MemberLevelChangeItem removed, int highest) {
        return removed.getFromLevel() > highest || levels.findById(removed.getFromLevel())
                .filter(level -> level.getIconFile() == null
                        && level.getName().equals(MemberLevels.defaultName(level.getLevelNo()))).isPresent();
    }

    private static String numbers(List<MemberLevelChangeItem> removed) {
        return "레벨 " + removed.stream().map(level -> String.valueOf(level.getFromLevel())).collect(Collectors.joining(", "));
    }
}
