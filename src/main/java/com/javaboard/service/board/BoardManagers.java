package com.javaboard.service.board;

import com.javaboard.domain.notification.NotificationType;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.service.acl.AclMembers;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;

/**
 * The members who look after a board, to tell them about new questions and reports: members given MANAGE on the board
 * (or its group, while the board follows it) by name or through a member group ({@link AclMembers}). Managers by member
 * level are not looked up (a level can be every member), nor top administrators, who use the admin screens. At most
 * {@value #MAX} members.
 */
@Component
public class BoardManagers {

    static final int MAX = 50;

    private final AclMembers members;
    private final ApplicationEventPublisher events;

    public BoardManagers(AclMembers members, ApplicationEventPublisher events) {
        this.members = members;
        this.events = events;
    }

    /**
     * Tells each of the board's managers, except {@code except} (who caused it, who hears of it another way; a visitor
     * is {@code null}), in the caller's transaction ({@link BoardManagersToldEvent}, made into notifications by the
     * notification module).
     */
    @Transactional
    public void tell(Long boardId, NotificationType type, Collection<Long> except, Long targetId, String link, String summary) {
        var managers = of(boardId).stream().filter(managerId -> !except.contains(managerId)).toList();
        if (!managers.isEmpty()) {
            events.publishEvent(new BoardManagersToldEvent(managers, type, targetId, link, summary));
        }
    }

    /**
     * What the managers were told of these targets needs nobody any more (a report handled, a question answered or
     * gone), in the caller's transaction: every manager's notification of it is read ({@link BoardWorkDoneEvent}).
     */
    @Transactional
    public void done(NotificationType type, Collection<Long> targetIds) {
        if (!targetIds.isEmpty()) {
            events.publishEvent(new BoardWorkDoneEvent(type, List.copyOf(targetIds)));
        }
    }

    /** In id order, so that telling them of two things at once cannot wait for each other. */
    @Transactional(readOnly = true)
    public List<Long> of(Long boardId) {
        return members.allowed(BoardAcl.BOARD, String.valueOf(boardId), AclPermission.MANAGE, MAX).stream().sorted().toList();
    }
}
