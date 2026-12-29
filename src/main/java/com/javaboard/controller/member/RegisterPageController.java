package com.javaboard.controller.member;

import com.javaboard.controller.FormErrors;
import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.member.RegisterForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.SignupLimit;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.MemberEmailCheck;
import com.javaboard.service.member.MemberSelfService;
import com.javaboard.service.member.verification.EmailVerificationService;
import com.javaboard.service.restriction.SiteRestrictions;
import jakarta.validation.Valid;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

/**
 * The sign-up page ({@code templates/register.html}); open to everyone. A new member then signs in. While signing up is
 * closed ({@link SiteRestrictions}) it only says so.
 */
@SitePage
public class RegisterPageController {

    private final MemberSelfService memberSelfService;
    private final SignupLimit signupLimit;
    private final EmailVerificationService emailVerification;
    private final MemberEmailCheck emailCheck;
    private final SiteRestrictions restrictions;

    public RegisterPageController(MemberSelfService memberSelfService, SignupLimit signupLimit,
                                  EmailVerificationService emailVerification, MemberEmailCheck emailCheck,
                                  SiteRestrictions restrictions) {
        this.restrictions = restrictions;
        this.emailCheck = emailCheck;
        this.emailVerification = emailVerification;
        this.memberSelfService = memberSelfService;
        this.signupLimit = signupLimit;
    }

    @GetMapping("/register")
    public String registerPage(Model model) {
        model.addAttribute("form", new RegisterForm());
        return "register";
    }

    @PostMapping("/register")
    public String register(@Valid @ModelAttribute("form") RegisterForm form, BindingResult result) {
        if (restrictions.signupClosed()) {
            return "redirect:/register";
        }
        try {
            // Every submission counts, invalid ones too (SignupLimit).
            signupLimit.count(AuditRecorder.currentOrigin().ipAddress());
            if (result.hasErrors()) {
                return "register";
            }
            emailCheck.requireTakesMail(form.getEmail());
            memberSelfService.register(form);
        } catch (BusinessException e) {
            FormErrors.reject(result, e);
            return "register";
        }
        return emailVerification.active() ? "redirect:/login?registered&verify" : "redirect:/login?registered";
    }
}
