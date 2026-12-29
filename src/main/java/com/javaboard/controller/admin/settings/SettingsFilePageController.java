package com.javaboard.controller.admin.settings;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.settings.SettingsFileService;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 설정 파일: what to put in the file is chosen here, and a chosen file is compared and applied. Super administrators only,
 * as it holds the settings only they see.
 */
@AdminMenu(value = SettingsFileService.MENU, label = "설정 파일", superAdminOnly = true, group = "사이트", order = 10,
        icon = "M8 18V4m0 0L4.5 7.5M8 4l3.5 3.5M16 6v14m0 0 3.5-3.5M16 20l-3.5-3.5")
@AdminPage
public class SettingsFilePageController {

    private final SettingsFileService file;

    public SettingsFilePageController(SettingsFileService file) {
        this.file = file;
    }

    @GetMapping(value = "/admin/settings-file", produces = MediaType.TEXT_HTML_VALUE)
    public String settingsFile(Model model) {
        model.addAttribute("choices", file.choices());
        return "admin/settings-file";
    }
}
