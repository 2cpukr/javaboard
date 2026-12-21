package com.javaboard.service.board;

import com.javaboard.domain.notification.NotificationType;

import java.util.List;

/**
 * Published by {@link BoardManagers#tell} in the caller's transaction: these managers of a board should hear about a
 * new 상담 문의 or report. The notification module turns it into notifications, so the board needs no notifications.
 */
public record BoardManagersToldEvent(List<Long> managerIds, NotificationType type, Long targetId, String link,
                                     String summary) {
}
