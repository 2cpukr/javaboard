package com.javaboard.service.board;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.dto.board.BoardGroupAdminView;
import com.javaboard.dto.board.BoardGroupRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.BoardGroupRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.service.acl.AclRuleService;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.common.IdCounts;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.javaboard.repository.board.BoardEntry;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Board groups ({@code board_groups}), on the admin menu {@value #MENU}. The code is fixed once created. A new group
 * starts with permissions that make its boards usable ({@link BoardAcl#NEW_GROUP_GRANTS}); a group with boards cannot
 * be deleted, and deleting one drops its permissions. Every change is audited in the same transaction.
 */
@Service
public class BoardGroupAdminService {

    public static final String MENU = "board-groups";

    private final BoardGroupRepository groups;
    private final BoardRepository boards;
    private final AclRuleService aclRules;
    private final AuditRecorder auditRecorder;
    private final DisplayTime displayTime;

    public BoardGroupAdminService(BoardGroupRepository groups, BoardRepository boards, AclRuleService aclRules,
                                  AuditRecorder auditRecorder, DisplayTime displayTime) {
        this.groups = groups;
        this.boards = boards;
        this.aclRules = aclRules;
        this.auditRecorder = auditRecorder;
        this.displayTime = displayTime;
    }

    /** Each group's boards (id, code, name, active) in their order there, by group id, for the 게시판 그룹 screen. */
    @Transactional(readOnly = true)
    public Map<Long, List<BoardEntry>> boardsByGroup() {
        return boards.findEntries().stream().collect(Collectors.groupingBy(BoardEntry::groupId, Collectors.toList()));
    }

    /** Every group in display order, with its number of boards. */
    @Transactional(readOnly = true)
    public List<BoardGroupAdminView> findAll() {
        var counts = IdCounts.of(boards.countByGroup());
        return groups.findAllByOrderBySortOrderAscIdAsc().stream()
                .map(group -> toView(group, counts.getOrDefault(group.getId(), 0L))).toList();
    }

    @Transactional
    public BoardGroupAdminView create(BoardGroupRequest request) {
        if (request.code() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "code", "영문 이름을 입력하세요.");
        }
        if (groups.existsByCode(request.code())) {
            throw new BusinessException(HttpStatus.CONFLICT, "code", "다른 그룹이 쓰는 영문 이름입니다.");
        }
        var group = groups.saveAndFlush(new BoardGroup(request.code(), request.name(), groups.nextSortOrder(), request.active()));
        aclRules.replace(BoardAcl.group(group.getId()), BoardAcl.NEW_GROUP_GRANTS);
        auditRecorder.recordAdminAction(AuditAction.BOARD_GROUP_CREATE, String.valueOf(group.getId()));
        return toView(group, 0);
    }

    @Transactional
    public BoardGroupAdminView update(Long id, BoardGroupRequest request) {
        var group = find(id);
        group.change(request.name(), request.active());
        auditRecorder.recordAdminAction(AuditAction.BOARD_GROUP_UPDATE, String.valueOf(id));
        return toView(group, boards.countByGroup().stream().filter(row -> id.equals(row[0]))
                .mapToLong(row -> (Long) row[1]).findFirst().orElse(0L));
    }

    @Transactional
    public void delete(Long id) {
        var group = find(id);
        if (boards.existsByGroup_Id(id)) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "게시판이 있는 그룹은 삭제할 수 없습니다. 게시판을 다른 그룹으로 옮기거나 먼저 삭제하세요.");
        }
        aclRules.forget(BoardAcl.group(id));
        groups.delete(group);
        auditRecorder.recordAdminAction(AuditAction.BOARD_GROUP_DELETE, String.valueOf(id));
    }

    private BoardGroup find(Long id) {
        return groups.findById(id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "게시판 그룹을 찾을 수 없습니다."));
    }

    private BoardGroupAdminView toView(BoardGroup group, long boardCount) {
        return new BoardGroupAdminView(group.getId(), group.getCode(), group.getName(), group.getSortOrder(),
                group.isActive(), boardCount, displayTime.format(group.getCreatedAt()));
    }
}
