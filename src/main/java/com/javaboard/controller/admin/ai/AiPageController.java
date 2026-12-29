package com.javaboard.controller.admin.ai;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.ai.AiAdminService;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** AI 설정: which AI is asked, whether each has its key, and what each costs. */
@AdminMenu(value = AiAdminService.MENU, label = "AI 설정", superAdminOnly = true, group = "AI", order = 54,
        icon = "M9.813 15.904 9 18.75l-.813-2.846a4.5 4.5 0 0 0-3.09-3.09L2.25 12l2.846-.813a4.5 4.5 0 0 0 3.09-3.09L9 5.25l.813 2.846a4.5 4.5 0 0 0 3.09 3.09L15.75 12l-2.846.813a4.5 4.5 0 0 0-3.09 3.09Z|M18.259 8.715 18 9.75l-.259-1.035a3.375 3.375 0 0 0-2.455-2.456L14.25 6l1.036-.259a3.375 3.375 0 0 0 2.455-2.456L18 2.25l.259 1.035a3.375 3.375 0 0 0 2.456 2.456L21.75 6l-1.035.259a3.375 3.375 0 0 0-2.456 2.456Z")
@AdminPage
public class AiPageController {

    private final AiAdminService service;

    public AiPageController(AiAdminService service) {
        this.service = service;
    }

    @GetMapping(value = "/admin/ai", produces = MediaType.TEXT_HTML_VALUE)
    public String ai(Model model) {
        model.addAttribute("ai", service.view());
        return "admin/ai";
    }
}
