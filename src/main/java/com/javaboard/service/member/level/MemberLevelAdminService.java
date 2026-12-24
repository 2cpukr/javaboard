package com.javaboard.service.member.level;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.MemberLevel;
import com.javaboard.domain.member.MemberLevelChange;
import com.javaboard.dto.member.level.LevelIconView;
import com.javaboard.dto.member.level.LevelUseView;
import com.javaboard.dto.member.level.MemberLevelRequest;
import com.javaboard.dto.member.level.MemberLevelView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.MemberLevelRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.audit.AuditRecorder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.IntStream;

/**
 * The admin levels page: the highest level, and each level's name and icon. Lowering the highest level
 * needs a level picked for everything ({@link MemberLevelUsage}) that uses a level above it, and moves them in the
 * same transaction. Raising it adds levels named "레벨 n". Audited in the same transaction.
 */
@Service
public class MemberLevelAdminService {

    static final String MENU = "member-levels";

    private final MemberLevelRepository levels;
    private final UserRepository users;
    private final MemberLevelMoves moves;
    private final MemberLevelHistory history;
    private final LevelIconStore icons;
    private final CurrentAdmin currentAdmin;
    private final AuditRecorder auditRecorder;
    private final ApplicationEventPublisher events;

    public MemberLevelAdminService(MemberLevelRepository levels, UserRepository users, MemberLevelMoves moves,
                                   MemberLevelHistory history, LevelIconStore icons, CurrentAdmin currentAdmin, AuditRecorder auditRecorder,
                                   ApplicationEventPublisher events) {
        this.levels = levels;
        this.users = users;
        this.moves = moves;
        this.history = history;
        this.icons = icons;
        this.currentAdmin = currentAdmin;
        this.auditRecorder = auditRecorder;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<MemberLevelView> list() {
        var counts = new HashMap<Integer, Long>();
        for (var row : users.countMembersByLevel()) {
            counts.put(((Number) row[0]).intValue(), ((Number) row[1]).longValue());
        }
        return levels.findAllByOrderByLevelNoAsc().stream().map(level -> new MemberLevelView(level.getLevelNo(),
                level.getName(), level.getIconFile(), icons.urlOf(level.getIconFile()),
                counts.getOrDefault(level.getLevelNo(), 0L))).toList();
    }

    /** What uses a level above {@code highest}, to pick a level for each before lowering; members first. */
    @Transactional(readOnly = true)
    public List<LevelUseView> usesAbove(int highest) {
        currentAdmin.require();
        requireRange(highest);
        return moves.above(highest).stream().map(use -> new LevelUseView(use.key(), use.label(), use.detail(),
                use.level(), use.members())).toList();
    }

    private static void requireRange(int highest) {
        if (highest <= MemberLevels.VISITOR || highest > MemberLevels.LIMIT) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "highest", "최고 레벨은 2~100이어야 합니다.");
        }
    }

    /**
     * Sets the highest level (2 to 100). Lowering it moves what uses the levels that go away to the level picked in
     * {@code picked} by its key; 409 listing what has none. A lowering can be undone ({@link MemberLevelUndoService}).
     */
    @Transactional
    public List<MemberLevelView> setHighest(int highest, Map<String, Integer> picked) {
        var admin = currentAdmin.require();
        requireRange(highest);
        history.hold();
        int current = (int) levels.count();
        String moved = "";
        if (highest < current) {
            var change = history.start(MemberLevelChange.Kind.HIGHEST, current, highest, admin.getUser().getId());
            var result = moves.move(highest, picked == null ? Map.of() : picked);
            moved = result.auditDetail();
            var removed = levels.findByLevelNoGreaterThan(highest);
            history.finish(change, removed, result.moved()); // keeps the icon files until it can no longer be undone
            levels.deleteAll(removed);
        } else if (highest > current) {
            levels.saveAll(IntStream.rangeClosed(current + 1, highest)
                    .mapToObj(level -> new MemberLevel(level, MemberLevels.defaultName(level))).toList());
        }
        if (highest != current) {
            auditRecorder.recordAdminAction(AuditAction.LEVEL_HIGHEST_UPDATE, String.valueOf(highest),
                    "from=" + current + ",to=" + highest + moved);
            events.publishEvent(new MemberLevelsChangedEvent());
        }
        return list();
    }

    /** Renames a level and sets or removes its icon; a replaced icon's file goes once the change commits. */
    @Transactional
    public MemberLevelView update(int levelNo, MemberLevelRequest request) {
        currentAdmin.require();
        var level = levels.findById(levelNo)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "레벨을 찾을 수 없습니다."));
        if (request.iconFile() != null && !request.iconFile().equals(level.getIconFile())
                && !icons.exists(request.iconFile())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "iconFile", "아이콘을 다시 올려 주세요.");
        }
        var changed = new ArrayList<String>();
        if (!request.name().equals(level.getName())) {
            changed.add("name");
        }
        if (!Objects.equals(request.iconFile(), level.getIconFile())) {
            changed.add("icon");
            icons.deleteAfterCommit(level.getIconFile());
        }
        if (!changed.isEmpty()) {
            level.change(request.name(), request.iconFile());
            auditRecorder.recordAdminAction(AuditAction.LEVEL_UPDATE, String.valueOf(levelNo),
                    "changed=" + String.join(",", changed));
            events.publishEvent(new MemberLevelsChangedEvent());
        }
        return list().stream().filter(view -> view.level() == levelNo).findFirst().orElseThrow();
    }

    /** Keeps an uploaded icon; it is used once a level is saved with its name. */
    public LevelIconView uploadIcon(MultipartFile file) {
        String name = icons.store(file);
        return new LevelIconView(name, icons.urlOf(name));
    }
}
