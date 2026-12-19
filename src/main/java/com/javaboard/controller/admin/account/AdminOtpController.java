package com.javaboard.controller.admin.account;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.otp.OtpAccounts;
import com.javaboard.security.otp.OtpCredentials;
import com.javaboard.security.otp.OtpEnrollment;
import com.javaboard.security.otp.OtpPolicy;
import com.javaboard.security.menu.AdminMenu;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Every administrator's own OTP ({@code /admin/otp}, linked from the header): set it up (scan, type the code), see how
 * many recovery codes are left, and turn it off with a current code while it is not required. New recovery codes are
 * shown once on {@code /admin/otp/codes}.
 */
@AdminMenu("dashboard")
@AdminPage
public class AdminOtpController {

    private final OtpCredentials credentials;
    private final OtpEnrollment enrollment;
    private final OtpAccounts accounts;
    private final OtpPolicy policy;

    public AdminOtpController(OtpCredentials credentials, OtpEnrollment enrollment, OtpAccounts accounts, OtpPolicy policy) {
        this.credentials = credentials;
        this.enrollment = enrollment;
        this.accounts = accounts;
        this.policy = policy;
    }

    @GetMapping(value = "/admin/otp", produces = MediaType.TEXT_HTML_VALUE)
    public String page(@AuthenticationPrincipal DatabaseUserPrincipal principal, HttpServletRequest request, Model model) {
        return view(principal, request, model);
    }

    @PostMapping("/admin/otp")
    public String enable(@AuthenticationPrincipal DatabaseUserPrincipal principal, @RequestParam(defaultValue = "") String code,
                         HttpServletRequest request, Model model) {
        var secret = enrollment.secret(request, principal.getUserId());
        if (secret.isEmpty() || credentials.enrolled(principal.getUserId())) {
            return "redirect:/admin/otp";
        }
        var codes = accounts.enable(secret.get(), code);
        if (codes.isEmpty()) {
            model.addAttribute("wrong", true);
            return view(principal, request, model);
        }
        enrollment.finish(request, codes.get());
        return "redirect:/admin/otp/codes";
    }

    @PostMapping("/admin/otp/disable")
    public String disable(@AuthenticationPrincipal DatabaseUserPrincipal principal, @RequestParam(defaultValue = "") String code,
                          HttpServletRequest request, Model model) {
        try {
            accounts.disable(code);
        } catch (BusinessException refused) {
            model.addAttribute("disableError", refused.getMessage());
            return view(principal, request, model);
        }
        return "redirect:/admin/otp";
    }

    @GetMapping(value = "/admin/otp/codes", produces = MediaType.TEXT_HTML_VALUE)
    public String newCodes(HttpServletRequest request, Model model) {
        var codes = enrollment.takeNewCodes(request);
        if (codes.isEmpty()) {
            return "redirect:/admin/otp";
        }
        model.addAttribute("codes", codes.get());
        return "admin/otp-codes";
    }

    private String view(DatabaseUserPrincipal principal, HttpServletRequest request, Model model) {
        boolean enabled = credentials.enrolled(principal.getUserId());
        model.addAttribute("enabled", enabled);
        model.addAttribute("required", policy.requiredFor(principal.getAdminUserId()));
        model.addAttribute("available", enrollment.available());
        if (enabled) {
            model.addAttribute("remainingCodes", credentials.remainingRecoveryCodes(principal.getUserId()));
        } else if (enrollment.available()) {
            model.addAttribute("enrollment", enrollment.start(request, principal.getUserId(), principal.getUsername()));
        }
        return "admin/otp";
    }
}
