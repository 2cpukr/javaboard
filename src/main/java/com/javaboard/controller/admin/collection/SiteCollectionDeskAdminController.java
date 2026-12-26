package com.javaboard.controller.admin.collection;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.controller.collection.SiteCollectionDeskController;
import com.javaboard.controller.collection.SiteCollectionDeskParts;
import com.javaboard.controller.collection.SiteCollectionDeskPlace;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.collection.site.SiteCollectionAdmin;
import org.springframework.web.bind.annotation.RequestMapping;

/** "사이트 모음" &gt; "고치기": whoever manages the menu changes any site collection. Its manager does on the site itself. */
@AdminPage
@AdminMenu(SiteCollectionAdmin.MENU)
@RequestMapping(SiteCollectionDeskAdminController.PATH)
public class SiteCollectionDeskAdminController extends SiteCollectionDeskController {

    static final String PATH = "/admin/" + SiteCollectionAdmin.MENU;

    public SiteCollectionDeskAdminController(SiteCollectionDeskParts parts) {
        super(parts, new SiteCollectionDeskPlace(PATH, "admin/site-collection", false));
    }
}
