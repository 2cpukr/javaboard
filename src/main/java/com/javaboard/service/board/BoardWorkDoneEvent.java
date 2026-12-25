package com.javaboard.service.board;

import com.javaboard.domain.notification.NotificationType;

import java.util.List;

/**
 * Published by {@link BoardManagers#done} in the caller's transaction: what a board's managers were told of these
 * targets is dealt with, so the notification module marks those notifications read.
 */
public record BoardWorkDoneEvent(NotificationType type, List<Long> targetIds) {
}
