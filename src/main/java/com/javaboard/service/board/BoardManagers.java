package com.javaboard.service.board;

import com.javaboard.domain.notification.NotificationType;
import com.javaboard.domain.security.AclEffect;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.service.acl.AclRuleStore;
import com.javaboard.service.acl.MemberAclService;
import com.javaboard.service.notification.NotificationService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;

/**
 * The members who look after a board, to tell them about new 상담 문의 and reports: members given MANAGE on the board
 * or its group by name (a member rule of the permission table), who still have it once every rule is weighed. Managers
 * by member group or level are not looked up (a level can be every member), nor top administrators, who use the
 * admin screens. At most {@value #MAX} members.
 */
@Component
public class BoardManagers {

    static final int MAX = 50;

    private final BoardDirectory directory;
    private final AclRuleStore rules;
    private final MemberAclService acl;
    private final NotificationService notifications;

    public BoardManagers(BoardDirectory directory, AclRuleStore rules, MemberAclService acl,
                         NotificationService notifications) {
        this.notifications = notifications;
        this.directory = directory;
        this.rules = rules;
        this.acl = acl;
    }

    /** Tells each of the board's managers, except {@code actorId} (who caused it), in the caller's transaction. */
    @Transactional
    public void tell(Long boardId, NotificationType type, Long actorId, Long targetId, String link, String summary) {
        for (var managerId : of(boardId)) {
            if (!managerId.equals(actorId)) {
                notifications.notify(managerId, type, null, targetId, link, summary);
            }
        }
    }

    @Transactional(readOnly = true)
    public List<Long> of(Long boardId) {
        var board = directory.byId(boardId);
        if (board.isEmpty()) {
            return List.of();
        }
        var named = new LinkedHashSet<Long>();
        for (var resource : List.of(BoardAcl.board(boardId), BoardAcl.group(board.get().groupId()))) {
            for (var rule : rules.rulesOf(resource)) {
                if (rule.getAction() == AclPermission.MANAGE && rule.getEffect() == AclEffect.ALLOW
                        && rule.getSubjectType() == AclSubjectType.USER) {
                    BoardAcl.id(rule.getSubjectKey()).ifPresent(named::add);
                }
            }
        }
        var key = String.valueOf(boardId);
        return named.stream()
                .filter(userId -> acl.permissionsOfMember(userId, BoardAcl.BOARD, key).contains(AclPermission.MANAGE))
                .limit(MAX).toList();
    }
}
