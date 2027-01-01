package com.javaboard.service.notification;

import com.javaboard.domain.notification.NotificationGroup;
import com.javaboard.security.AdminAccounts;
import org.springframework.stereotype.Component;

/** Site mailings go to members; the top administrator is not one of them (MemberAudience). */
@Component
class SiteNewsOffer implements NotificationGroupOffer {

    private final AdminAccounts admins;

    SiteNewsOffer(AdminAccounts admins) {
        this.admins = admins;
    }

    @Override
    public NotificationGroup group() {
        return NotificationGroup.SITE_NEWS;
    }

    @Override
    public boolean offeredTo(Long memberId) {
        return !admins.isSuperAdmin(memberId);
    }
}
