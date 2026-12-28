package com.javaboard.service.notification;

import com.javaboard.domain.notification.NotificationGroup;

/**
 * Whether a member can get a group of notifications that only some members, or only some sites, have. The module the
 * notifications come from answers for its group; the settings hide a group whose answer is no.
 */
public interface NotificationGroupOffer {

    NotificationGroup group();

    boolean offeredTo(Long memberId);
}
