package com.javaboard.controller.admin.collection;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.controller.collection.SiteCollectionDeskController;
import com.javaboard.controller.collection.SiteCollectionDeskParts;
import com.javaboard.controller.collection.SiteCollectionDeskPlace;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.collection.site.SiteCollectionStaff;
import org.springframework.web.bind.annotation.RequestMapping;

/** "모음" &gt; "모음 고치기": whoever manages the menu changes the site's 모음. Its managers do on the site itself. */
@AdminPage
@AdminMenu(SiteCollectionStaff.MENU)
@RequestMapping(SiteCollectionDeskAdminController.PATH)
public class SiteCollectionDeskAdminController extends SiteCollectionDeskController {

    static final String PATH = "/admin/" + SiteCollectionStaff.MENU + "/desk";

    public SiteCollectionDeskAdminController(SiteCollectionDeskParts parts) {
        super(parts, new SiteCollectionDeskPlace(PATH, "admin/site-collection", false));
    }
}
