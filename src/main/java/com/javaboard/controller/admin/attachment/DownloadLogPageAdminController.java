package com.javaboard.controller.admin.attachment;

import com.javaboard.controller.admin.AdminListPage;
import com.javaboard.controller.admin.AdminPage;
import com.javaboard.dto.attachment.DownloadLogFilter;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.attachment.DownloadLogQueryService;
import com.javaboard.service.member.LogPersonalViewService;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

/** The download history screen: every attachment download and original-image opening, newest first. */
@AdminMenu(value = DownloadLogQueryService.MENU, label = "다운로드 기록", group = "게시판", order = 43,
        icon = "M3 16.5v2.25A2.25 2.25 0 0 0 5.25 21h13.5A2.25 2.25 0 0 0 21 18.75V16.5M16.5 12 12 16.5m0 0L7.5 12m4.5 4.5V3")
@AdminPage
public class DownloadLogPageAdminController {

    private final DownloadLogQueryService downloads;
    private final LogPersonalViewService personal;

    public DownloadLogPageAdminController(DownloadLogQueryService downloads, LogPersonalViewService personal) {
        this.downloads = downloads;
        this.personal = personal;
    }

    /** Narrowed as {@link DownloadLogFilter} says; {@code page} is 1-based. */
    @GetMapping(value = "/admin/attachment-downloads", produces = MediaType.TEXT_HTML_VALUE)
    public String downloadsPage(@RequestParam(required = false) Long board, @RequestParam(required = false) String field,
                                @RequestParam(required = false) String value, @RequestParam(required = false) Long same,
                                @RequestParam(defaultValue = "1") int page, Model model) {
        var filter = DownloadLogFilter.of(board, field, value, same);
        AdminListPage.show(model, "downloads", page, number -> downloads.page(filter, number));
        model.addAttribute("boards", downloads.boards());
        model.addAttribute("filter", filter);
        model.addAttribute("sameIp", downloads.addressName(filter));
        model.addAttribute("fields", DownloadLogFilter.Field.values());
        model.addAttribute("retentionMonths", downloads.retentionMonths());
        return "admin/attachment-downloads";
    }

    /** The row's "개인정보 보기": its nickname and IP whole, audited and limited. */
    @PostMapping(value = "/api/admin/attachment-downloads/{id}/personal", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public LogPersonal personal(@PathVariable Long id) {
        return personal.show(DownloadLogQueryService.MENU, id, downloads::personal);
    }
}
