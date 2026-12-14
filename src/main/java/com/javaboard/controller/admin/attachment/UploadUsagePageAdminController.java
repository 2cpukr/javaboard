package com.javaboard.controller.admin.attachment;

import com.javaboard.controller.admin.AdminListPage;
import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.attachment.UploadQuota;
import com.javaboard.service.attachment.UploadUsageQueryService;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** The upload usage screen: how many files and bytes each member uploaded on a day, against the daily limits. */
@AdminMenu(value = UploadUsageQueryService.MENU, label = "업로드 사용량", group = "게시판", order = 45,
        icon = "M3 16.5v2.25A2.25 2.25 0 0 0 5.25 21h13.5A2.25 2.25 0 0 0 21 18.75V16.5m-13.5-9L12 3m0 0 4.5 4.5M12 3v13.5")
@AdminPage
public class UploadUsagePageAdminController {

    private final UploadUsageQueryService usage;

    public UploadUsagePageAdminController(UploadUsageQueryService usage) {
        this.usage = usage;
    }

    /** {@code day} is {@code yyyy-MM-dd} (today by default); {@code page} is 1-based. */
    @GetMapping(value = "/admin/upload-usage", produces = MediaType.TEXT_HTML_VALUE)
    public String usagePage(@RequestParam(required = false) String day, @RequestParam(defaultValue = "1") int page,
                            Model model) {
        var chosen = usage.day(day);
        AdminListPage.show(model, "usage", page, number -> usage.page(chosen, number));
        model.addAttribute("day", chosen);
        model.addAttribute("today", usage.today());
        model.addAttribute("earliest", usage.today().minusDays(UploadQuota.KEEP_DAYS));
        model.addAttribute("countLimit", usage.countLimit());
        model.addAttribute("megabytesLimit", usage.megabytesLimit());
        model.addAttribute("listUrl", "/admin/upload-usage?day=" + chosen);
        return "admin/upload-usage";
    }
}
