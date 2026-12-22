package com.javaboard.controller.admin.presence;

import com.javaboard.controller.admin.AdminListPage;
import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.online.CurrentVisitorList;
import com.javaboard.service.online.CurrentVisitorList.Kind;
import com.javaboard.service.presence.CurrentVisitors;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Arrays;

/** 현재 접속자: members, guests, robots and AI apps on the site now, opened from the dashboard card or the menu. */
@AdminMenu(value = CurrentVisitorList.MENU, label = "현재 접속자", group = "회원", order = 30,
        icon = "M9.348 14.652a3.75 3.75 0 0 1 0-5.304m5.304 0a3.75 3.75 0 0 1 0 5.304m-7.425 2.121a6.75 6.75 0 0 1 0-9.546m9.546 0a6.75 6.75 0 0 1 0 9.546M5.106 18.894c-3.808-3.807-3.808-9.98 0-13.788m13.788 0c3.808 3.807 3.808 9.98 0 13.788M12 12h.008v.008H12V12Zm.375 0a.375.375 0 1 1-.75 0 .375.375 0 0 1 .75 0Z")
@AdminPage
public class CurrentVisitorsPageController {

    private final CurrentVisitorList list;
    private final CurrentVisitors visitors;

    public CurrentVisitorsPageController(CurrentVisitorList list, CurrentVisitors visitors) {
        this.list = list;
        this.visitors = visitors;
    }

    /** {@code kind} is one of {@link Kind} in lower case; anything else shows everyone. */
    @GetMapping(value = "/admin/current-visitors", produces = MediaType.TEXT_HTML_VALUE)
    public String list(@RequestParam(required = false) String kind, @RequestParam(defaultValue = "1") int page,
                       Model model) {
        var chosen = Arrays.stream(Kind.values()).filter(value -> value.name().equalsIgnoreCase(kind)).findFirst()
                .orElse(null);
        AdminListPage.show(model, "entries", page, number -> list.page(chosen, number));
        model.addAttribute("counts", list.counts());
        model.addAttribute("kinds", Kind.values());
        model.addAttribute("chosen", chosen);
        model.addAttribute("visitorMinutes", visitors.window().toMinutes());
        model.addAttribute("listUrl", "/admin/current-visitors"
                + (chosen == null ? "" : "?kind=" + chosen.name().toLowerCase(java.util.Locale.ROOT)));
        return "admin/current-visitors";
    }
}
