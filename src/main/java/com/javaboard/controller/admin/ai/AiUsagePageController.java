package com.javaboard.controller.admin.ai;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.ai.AiUsage;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;

/** AI 사용 통계: calls, tokens and the estimated cost by AI and by day. */
@AdminMenu(value = AiUsage.MENU, label = "AI 사용 통계", superAdminOnly = true, group = "AI", order = 56,
        icon = "M3 13.125C3 12.504 3.504 12 4.125 12h2.25c.621 0 1.125.504 1.125 1.125v6.75C7.5 20.496 6.996 21 6.375 21h-2.25A1.125 1.125 0 0 1 3 19.875v-6.75ZM9.75 8.625c0-.621.504-1.125 1.125-1.125h2.25c.621 0 1.125.504 1.125 1.125v11.25c0 .621-.504 1.125-1.125 1.125h-2.25a1.125 1.125 0 0 1-1.125-1.125V8.625ZM16.5 4.125c0-.621.504-1.125 1.125-1.125h2.25C20.496 3 21 3.504 21 4.125v15.75c0 .621-.504 1.125-1.125 1.125h-2.25a1.125 1.125 0 0 1-1.125-1.125V4.125Z")
@AdminPage
public class AiUsagePageController {

    private final AiUsage usage;

    public AiUsagePageController(AiUsage usage) {
        this.usage = usage;
    }

    /** {@code from} and {@code to} are days, both included (the last 30 by default). */
    @GetMapping(value = "/admin/ai-usage", produces = MediaType.TEXT_HTML_VALUE)
    public String usage(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to, Model model) {
        var period = usage.period(from, to);
        model.addAttribute("period", period);
        model.addAttribute("usage", usage.view(period));
        return "admin/ai-usage";
    }
}
