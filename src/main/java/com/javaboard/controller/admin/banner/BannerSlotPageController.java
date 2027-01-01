package com.javaboard.controller.admin.banner;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.banner.BannerHover;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.banner.BannerSalesDesk;
import com.javaboard.service.banner.BannerSlotOverview;
import com.javaboard.service.banner.BlockedAdNotice;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 배너 위치 관리: every place banners can show, on which devices, switched on or off, with its groups, live banners and
 * mouse effect ({@link BannerSlotApiController}).
 */
@AdminMenu(value = BannerSlotPageController.MENU, label = "배너 위치 관리", group = "배너", order = 62,
        icon = "M15 10.5a3 3 0 1 1-6 0 3 3 0 0 1 6 0Z M19.5 10.5c0 7.142-7.5 11.25-7.5 11.25S4.5 17.642 4.5 10.5a7.5 7.5 0 1 1 15 0Z")
@AdminPage
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
public class BannerSlotPageController {

    public static final String MENU = "banner-slots";

    private final BannerSlotOverview overview;
    private final BlockedAdNotice blockedAdNotice;
    private final BannerSalesDesk sold;

    public BannerSlotPageController(BannerSlotOverview overview, BlockedAdNotice blockedAdNotice, BannerSalesDesk sold) {
        this.overview = overview;
        this.blockedAdNotice = blockedAdNotice;
        this.sold = sold;
    }

    @GetMapping(value = "/admin/" + MENU, produces = MediaType.TEXT_HTML_VALUE)
    public String slots(Model model) {
        model.addAttribute("slots", overview.slots());
        model.addAttribute("offers", sold.offers());
        model.addAttribute("hovers", BannerHover.values());
        model.addAttribute("blockedNotice", blockedAdNotice.text());
        model.addAttribute("blockedNoticeMax", BlockedAdNotice.MAX_LENGTH);
        return "admin/banner-slots";
    }
}
