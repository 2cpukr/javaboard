package com.javaboard.controller.admin.banner;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.banner.BannerDevice;
import com.javaboard.domain.banner.BannerSlot;
import com.javaboard.domain.common.ShowingStatus;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.banner.BannerAdminView;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.banner.BannerAdminService;
import com.javaboard.service.banner.BannerGroupAdminService;
import com.javaboard.service.banner.BannerImageStore;
import com.javaboard.service.banner.BannerSalesDesk;
import com.javaboard.service.banner.BannerSettings;
import com.javaboard.service.banner.BannerSlotSettings;
import com.javaboard.service.board.VisitorSamples;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.stream.Collectors;

@AdminMenu(value = BannerAdminService.MENU, label = "배너 관리", group = "배너", order = 63,
        icon = "m2.25 15.75 5.159-5.159a2.25 2.25 0 0 1 3.182 0l5.159 5.159m-1.5-1.5 1.409-1.409a2.25 2.25 0 0 1 3.182 0l2.909 2.909m-18 3.75h16.5a1.5 1.5 0 0 0 1.5-1.5V6a1.5 1.5 0 0 0-1.5-1.5H3.75A1.5 1.5 0 0 0 2.25 6v12a1.5 1.5 0 0 0 1.5 1.5Zm10.5-11.25h.008v.008h-.008V8.25Zm.375 0a.375.375 0 1 1-.75 0 .375.375 0 0 1 .75 0Z")
@AdminPage
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
public class BannerPageController {

    private final BannerAdminService banners;
    private final BannerGroupAdminService groups;
    private final BannerImageStore images;
    private final BannerSettings settings;
    private final BannerSlotSettings switches;
    private final VisitorSamples samples;
    private final BannerSalesDesk sold;

    public BannerPageController(BannerAdminService banners, BannerGroupAdminService groups, BannerImageStore images,
                                BannerSettings settings, BannerSlotSettings switches, VisitorSamples samples, BannerSalesDesk sold) {
        this.banners = banners;
        this.groups = groups;
        this.images = images;
        this.settings = settings;
        this.switches = switches;
        this.samples = samples;
        this.sold = sold;
    }

    @GetMapping(value = "/admin/banners", produces = MediaType.TEXT_HTML_VALUE)
    public String banners(Model model) {
        var all = banners.findAll();
        model.addAttribute("banners", all);
        model.addAttribute("sellers", sold.sellers());
        model.addAttribute("statuses", ShowingStatus.values());
        model.addAttribute("counts", all.stream().collect(Collectors.groupingBy(BannerAdminView::status, Collectors.counting())));
        model.addAttribute("groups", groups.findAll());
        model.addAttribute("slots", BannerSlot.values());
        model.addAttribute("offSlots", switches.off().stream().map(BannerSlot::name).toList());
        model.addAttribute("fixedSlots", switches.fixed().stream().map(BannerSlot::name).toList());
        model.addAttribute("samples", samples.find());
        model.addAttribute("devices", BannerDevice.values());
        model.addAttribute("maxImageBytes", images.maxBytes());
        model.addAttribute("flushSeconds", settings.flushSeconds());
        model.addAttribute("minFlushSeconds", BannerSettings.MIN_FLUSH_SECONDS);
        model.addAttribute("maxFlushSeconds", BannerSettings.MAX_FLUSH_SECONDS);
        return "admin/banners";
    }
}
