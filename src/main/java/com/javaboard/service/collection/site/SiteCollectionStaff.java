package com.javaboard.service.collection.site;

import com.javaboard.domain.security.AclPermission;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.security.menu.AdminMenuAccess;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Who works on every site collection in the admin area: super administrators, and administrators given the menu
 * "사이트 모음" (user decision 2026-12-26). READ is the list only; MANAGE makes, gives away, changes and deletes them.
 */
@Component
public class SiteCollectionStaff {

    private final CurrentAdmin currentAdmin;
    private final AdminMenuAccess menus;

    public SiteCollectionStaff(CurrentAdmin currentAdmin, AdminMenuAccess menus) {
        this.currentAdmin = currentAdmin;
        this.menus = menus;
    }

    /** Refuses (403) who may not see the list. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireReader() {
        currentAdmin.require();
        menus.require(SiteCollectionAdmin.MENU, AclPermission.READ);
    }

    /** Refuses (403) who may not change every collection. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireManager() {
        currentAdmin.require();
        menus.require(SiteCollectionAdmin.MENU, AclPermission.MANAGE);
    }

    /** Whether this is an administrator, signed in to the admin area, who changes every collection. */
    public boolean manages(Authentication authentication) {
        return menus.can(authentication, SiteCollectionAdmin.MENU, AclPermission.MANAGE);
    }
}
