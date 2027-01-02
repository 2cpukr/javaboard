package com.javaboard.controller.admin.banner;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.banner.BannerScreen;
import com.javaboard.domain.banner.BannerSlot;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.banner.BannerGroupAdminService;
import com.javaboard.service.banner.BannerSalesDesk;
import com.javaboard.service.banner.BannerSlotSettings;
import com.javaboard.service.board.VisitorSamples;
import com.javaboard.service.board.home.HomeBannerPlaces;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@AdminMenu(value = BannerGroupAdminService.MENU, label = "배너 그룹", group = "배너", order = 61,
        icon = "M3.75 6A2.25 2.25 0 0 1 6 3.75h2.25A2.25 2.25 0 0 1 10.5 6v2.25a2.25 2.25 0 0 1-2.25 2.25H6a2.25 2.25 0 0 1-2.25-2.25V6ZM3.75 15.75A2.25 2.25 0 0 1 6 13.5h2.25a2.25 2.25 0 0 1 2.25 2.25V18a2.25 2.25 0 0 1-2.25 2.25H6A2.25 2.25 0 0 1 3.75 18v-2.25ZM13.5 6a2.25 2.25 0 0 1 2.25-2.25H18A2.25 2.25 0 0 1 20.25 6v2.25A2.25 2.25 0 0 1 18 10.5h-2.25a2.25 2.25 0 0 1-2.25-2.25V6ZM13.5 15.75a2.25 2.25 0 0 1 2.25-2.25H18a2.25 2.25 0 0 1 2.25 2.25V18A2.25 2.25 0 0 1 18 20.25h-2.25A2.25 2.25 0 0 1 13.5 18v-2.25Z")
@AdminPage
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
public class BannerGroupPageController {

    private final BannerGroupAdminService service;
    private final BannerSlotSettings switches;
    private final VisitorSamples samples;
    private final HomeBannerPlaces homePlaces;
    private final BannerSalesDesk sold;

    public BannerGroupPageController(BannerGroupAdminService service, BannerSlotSettings switches, VisitorSamples samples,
                                     HomeBannerPlaces homePlaces, BannerSalesDesk sold) {
        this.service = service;
        this.switches = switches;
        this.samples = samples;
        this.homePlaces = homePlaces;
        this.sold = sold;
    }

    @GetMapping(value = "/admin/banner-groups", produces = MediaType.TEXT_HTML_VALUE)
    public String bannerGroups(Model model) {
        model.addAttribute("groups", service.findAll());
        model.addAttribute("offers", sold.offers());
        model.addAttribute("sold", sold.tellingByGroup());
        model.addAttribute("paid", sold.paidByGroup());
        model.addAttribute("slots", BannerSlot.values());
        model.addAttribute("screens", BannerScreen.values());
        model.addAttribute("offSlots", switches.off().stream().map(BannerSlot::name).toList());
        model.addAttribute("fixedSlots", switches.fixed().stream().map(BannerSlot::name).toList());
        model.addAttribute("samples", samples.find());
        model.addAttribute("homeLayout", homePlaces.layout());
        return "admin/banner-groups";
    }
}
