package com.javaboard.controller.minigame;

import com.javaboard.domain.security.AclPermission;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.service.report.BoardReportQueryService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/** Who takes candidates and photos down at once on the daily vote's page: administrators who handle reports. */
@Component
class DailyVoteAdministrators {

    private final AdminMenuAccess menus;

    DailyVoteAdministrators(AdminMenuAccess menus) {
        this.menus = menus;
    }

    boolean are(Authentication authentication) {
        return menus.can(authentication, BoardReportQueryService.MENU, AclPermission.MANAGE);
    }
}
