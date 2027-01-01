package com.javaboard.service.notification;

import com.javaboard.domain.notification.NotificationGroup;
import com.javaboard.security.AdminAccounts;
import org.springframework.stereotype.Component;

/** Everyone gets messages except the top administrator, who has no message box. */
@Component
class MessagesOffer implements NotificationGroupOffer {

    private final AdminAccounts admins;

    MessagesOffer(AdminAccounts admins) {
        this.admins = admins;
    }

    @Override
    public NotificationGroup group() {
        return NotificationGroup.MESSAGES;
    }

    @Override
    public boolean offeredTo(Long memberId) {
        return !admins.isSuperAdmin(memberId);
    }
}
