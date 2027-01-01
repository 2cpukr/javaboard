package com.javaboard.service.mcp;

import com.javaboard.domain.notification.NotificationGroup;
import com.javaboard.security.AdminAccounts;
import com.javaboard.service.notification.NotificationGroupOffer;
import org.springframework.stereotype.Component;

/** AI app notifications exist only where members can connect AI apps; the top administrator connects none. */
@Component
class AiAppsOffer implements NotificationGroupOffer {

    private final McpSettings settings;
    private final AdminAccounts admins;

    AiAppsOffer(McpSettings settings, AdminAccounts admins) {
        this.admins = admins;
        this.settings = settings;
    }

    @Override
    public NotificationGroup group() {
        return NotificationGroup.AI_APPS;
    }

    @Override
    public boolean offeredTo(Long memberId) {
        return settings.memberEnabled() && !admins.isSuperAdmin(memberId);
    }
}
