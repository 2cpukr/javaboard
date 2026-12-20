package com.javaboard.controller.admin.mail;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.mail.MailAdminService;
import com.javaboard.service.member.verification.EmailVerificationSettings;
import com.javaboard.service.member.verification.MemberMailAdminService;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

/** 메일 설정: the SMTP server, a test mail, and email verification at sign-up with its mail template. */
@AdminMenu(value = MailAdminService.MENU, label = "메일 설정", superAdminOnly = true, group = "사이트", order = 15,
        icon = "M21.75 6.75v10.5a2.25 2.25 0 0 1-2.25 2.25h-15a2.25 2.25 0 0 1-2.25-2.25V6.75m19.5 0A2.25 2.25 0 0 0 19.5 4.5h-15a2.25 2.25 0 0 0-2.25 2.25m19.5 0v.243a2.25 2.25 0 0 1-1.07 1.916l-7.5 4.615a2.25 2.25 0 0 1-2.36 0L3.32 8.91a2.25 2.25 0 0 1-1.07-1.916V6.75")
@AdminPage
public class MailPageController {

    private final MemberMailAdminService service;

    public MailPageController(MemberMailAdminService service) {
        this.service = service;
    }

    @GetMapping(value = "/admin/mail", produces = MediaType.TEXT_HTML_VALUE)
    public String mail(Model model) {
        model.addAttribute("mail", service.view());
        model.addAttribute("placeholders", List.of(EmailVerificationSettings.SITE_NAME,
                EmailVerificationSettings.LINK, EmailVerificationSettings.HOURS));
        return "admin/mail";
    }
}
