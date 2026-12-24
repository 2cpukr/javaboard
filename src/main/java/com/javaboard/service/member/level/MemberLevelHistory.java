package com.javaboard.service.member.level;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.member.MemberLevel;
import com.javaboard.domain.member.MemberLevelChange;
import com.javaboard.domain.member.MemberLevelChangeItem;
import com.javaboard.repository.member.MemberLevelBeforeRepository;
import com.javaboard.repository.member.MemberLevelChangeItemRepository;
import com.javaboard.repository.member.MemberLevelChangeRepository;
import com.javaboard.repository.member.MemberLevelRepository;
import com.javaboard.service.member.level.MemberLevelUsage.Moved;
import com.javaboard.service.system.JobLabel;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * The latest change of many members' levels, kept so {@link MemberLevelUndoService} can take it back (V131): each
 * moved member's level before, and for a lowered highest level what else it changed. Only the latest one: the next
 * change, undoing it or {@link #KEPT} removes it, and with it the icon files of removed levels.
 */
@Component
public class MemberLevelHistory {

    /** How long a change can be undone. */
    static final Duration KEPT = Duration.ofDays(30);
    private static final String LEVEL_KEY = "level:";

    private final MemberLevelChangeRepository changes;
    private final MemberLevelChangeItemRepository items;
    private final MemberLevelBeforeRepository before;
    private final MemberLevelRepository levels;
    private final LevelIconStore icons;

    public MemberLevelHistory(MemberLevelChangeRepository changes, MemberLevelChangeItemRepository items,
                              MemberLevelBeforeRepository before, MemberLevelRepository levels, LevelIconStore icons) {
        this.changes = changes;
        this.items = items;
        this.before = before;
        this.levels = levels;
        this.icons = icons;
    }

    /** Makes other changes of many members' levels wait until this transaction ends. */
    void hold() {
        levels.lockRow(MemberLevels.VISITOR);
    }

    /** Starts keeping a new change in place of the one before. */
    MemberLevelChange start(MemberLevelChange.Kind kind, int from, int to, Long adminUserId) {
        forget();
        return changes.save(new MemberLevelChange(kind, from, to, adminUserId));
    }

    /** Moves the members at {@code from} to {@code through} to {@code to}, noting where they were; returns how many. */
    int moveMembers(int from, int through, int to) {
        return before.note(from, through, to) == 0 ? 0 : before.moveNoted(to, Instant.now());
    }

    /** Ends a change: how many members it moved, the levels it removed and what else it moved. */
    void finish(MemberLevelChange change, List<MemberLevel> removed, List<Moved> moved) {
        change.moved((int) before.count());
        removed.forEach(level -> items.save(new MemberLevelChangeItem(LEVEL_KEY + level.getLevelNo(),
                MemberLevelAdminService.MENU, level.getName(), level.getLevelNo(), 0, level.getIconFile())));
        moved.forEach(one -> items.save(new MemberLevelChangeItem(one.key(), one.menu(), one.label(), one.from(), one.to(),
                one.state())));
    }

    /** The change that can be undone, if any. */
    public Optional<MemberLevelChange> latest(MemberLevelChange.Kind kind) {
        return changes.findFirstByOrderByIdDesc().filter(change -> change.getKind() == kind);
    }

    /** The levels the latest change removed: number, name ({@code label}) and icon file ({@code state}). */
    List<MemberLevelChangeItem> removedLevels() {
        return items.findAllByOrderByIdAsc().stream().filter(item -> item.getItemKey().startsWith(LEVEL_KEY)).toList();
    }

    /** What else the latest change moved. */
    List<Moved> moved() {
        return items.findAllByOrderByIdAsc().stream().filter(item -> !item.getItemKey().startsWith(LEVEL_KEY))
                .map(item -> new Moved(item.getItemKey(), item.getMenu(), item.getLabel(), item.getFromLevel(),
                        item.getToLevel(), item.getState())).toList();
    }

    /** A member's level was changed on its own: undoing leaves them alone. */
    void changedAlone(Long userId) {
        before.forget(userId);
    }

    /** Drops the kept change; an icon goes with it unless its level is back. */
    void forget() {
        removedLevels().stream().map(MemberLevelChangeItem::getState)
                .filter(icon -> icon != null && !levels.existsByIconFile(icon)).forEach(icons::deleteAfterCommit);
        items.deleteAllInBatch();
        before.deleteAllInBatch();
        changes.deleteAllInBatch();
    }

    @JobLabel("오래된 레벨 변경 되돌리기 기록 지우기")
    @Scheduled(cron = "${javaboard.member-level.undo-cleanup-cron:0 55 4 * * *}", zone = "${" + StorageTimeZone.PROPERTY + ":Asia/Seoul}")
    @Transactional
    public void run() {
        forgetBefore(Instant.now().minus(KEPT));
    }

    /** Drops the kept change if it was made before {@code time}. */
    @Transactional
    public void forgetBefore(Instant time) {
        hold();
        if (changes.findFirstByOrderByIdDesc().filter(change -> change.getCreatedAt().isBefore(time)).isPresent()) {
            forget();
        }
    }
}
