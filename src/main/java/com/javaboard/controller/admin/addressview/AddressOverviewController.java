package com.javaboard.controller.admin.addressview;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.addressview.AddressOverviewService;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseBody;

/**
 * "IP 모아 보기": everything the records say about the IP address of one row, opened by clicking the address on any record
 * screen. It belongs to the menu of that row, which {@link AddressOverviewService} checks.
 */
@AdminMenu(AdminMenu.CHECKED_BY_SERVICE)
@AdminPage
public class AddressOverviewController {

    private final AddressOverviewService overviews;

    public AddressOverviewController(AddressOverviewService overviews) {
        this.overviews = overviews;
    }

    /** {@code log} is the record ({@code rate-limits}, {@code not-found}, ...) and {@code id} its row. */
    @GetMapping(value = "/admin/ip-activity/{log}/{id}", produces = MediaType.TEXT_HTML_VALUE)
    public String overview(@PathVariable String log, @PathVariable long id, Model model) {
        var overview = overviews.of(log, id);
        model.addAttribute("overview", overview);
        // The menu is the row's, so only the service knows whether it may be managed.
        model.addAttribute("adminReadOnly", !overview.canOpen());
        return "admin/ip-activity";
    }

    /** "개인정보 보기": the address whole, audited and limited. */
    @PostMapping(value = "/api/admin/ip-activity/{log}/{id}/personal", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public LogPersonal personal(@PathVariable String log, @PathVariable long id) {
        return overviews.open(log, id);
    }
}
