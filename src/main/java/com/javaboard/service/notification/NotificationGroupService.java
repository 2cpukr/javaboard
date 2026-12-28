package com.javaboard.service.notification;

import com.javaboard.domain.notification.NotificationGroup;
import com.javaboard.domain.notification.NotificationGroupOff;
import com.javaboard.domain.notification.NotificationType;
import com.javaboard.dto.notification.NotificationGroupChoice;
import com.javaboard.repository.notification.NotificationGroupOffRepository;
import com.javaboard.repository.notification.NotificationRepository;
import com.javaboard.service.board.ManagedBoards;
import com.javaboard.service.mcp.McpSettings;
import com.javaboard.service.member.MemberLookup;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * Which kinds of notifications ({@link NotificationGroup}) a member is told about by the login alert and app push.
 * Everything is on until the member switches it off; the notifications page keeps them all.
 */
@Service
public class NotificationGroupService {

    private final NotificationGroupOffRepository offs;
    private final NotificationRepository notifications;
    private final MemberLookup members;
    private final ManagedBoards managedBoards;
    private final McpSettings mcp;

    public NotificationGroupService(NotificationGroupOffRepository offs, NotificationRepository notifications,
                                    MemberLookup members, ManagedBoards managedBoards, McpSettings mcp) {
        this.offs = offs;
        this.notifications = notifications;
        this.members = members;
        this.managedBoards = managedBoards;
        this.mcp = mcp;
    }

    /** What the member's settings show: the groups they can get, in declaration order. */
    @Transactional(readOnly = true)
    public List<NotificationGroupChoice> choices(Long memberId) {
        var off = offs.findGroupsOf(memberId);
        return Arrays.stream(NotificationGroup.values()).filter(group -> offered(group, memberId))
                .map(group -> new NotificationGroupChoice(group, group.label(), group.description(), !off.contains(group),
                        group.choosable())).toList();
    }

    private boolean offered(NotificationGroup group, Long memberId) {
        return switch (group) {
            case BOARD_WORK -> {
                var boards = managedBoards.of(memberId);
                yield boards == null || !boards.isEmpty();
            }
            case AI_APPS -> mcp.memberEnabled();
            default -> !group.silent();
        };
    }

    /** Whether a new notification of this type is announced to the member. */
    @Transactional(readOnly = true)
    public boolean announces(Long memberId, NotificationType type) {
        var group = NotificationGroup.of(type);
        return !group.silent() && (!group.choosable() || !offs.existsByUserIdAndGroup(memberId, group));
    }

    /** How many unread notifications the login alert tells the member about. */
    @Transactional(readOnly = true)
    public long unreadAnnounced(Long memberId) {
        return notifications.countByUserIdAndReadAtIsNullAndTypeIn(memberId,
                NotificationGroup.announcedTypes(offs.findGroupsOf(memberId)));
    }

    /** Saves what the member changed on a form that showed {@code before} on among {@code shown}. */
    @Transactional
    public void change(Long memberId, Set<NotificationGroup> shown, Set<NotificationGroup> before, Set<NotificationGroup> on) {
        shown.stream().filter(group -> group.choosable() && before.contains(group) != on.contains(group)).sorted()
                .forEach(group -> set(memberId, group, on.contains(group)));
    }

    /** Switches one group on or off; one that cannot be chosen stays as it is. */
    @Transactional
    public void set(Long memberId, NotificationGroup group, boolean on) {
        if (!group.choosable() || !members.lockMember(memberId)) {
            return;
        }
        if (on) {
            offs.switchOn(memberId, group);
        } else if (!offs.existsByUserIdAndGroup(memberId, group)) {
            offs.save(new NotificationGroupOff(memberId, group));
        }
    }
}
