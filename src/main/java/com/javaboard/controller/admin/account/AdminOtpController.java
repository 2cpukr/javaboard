package com.javaboard.controller.admin.account;

import com.javaboard.controller.admin.login.AdminGithubSignInController;
import com.javaboard.security.github.GithubAccounts;
import com.javaboard.security.github.GithubFlows;
import com.javaboard.security.github.GithubSecondFactor;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.security.AdminRole;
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
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Every administrator's own second sign-in step ({@code /admin/otp}, "2단계 인증", linked from the header): an OTP app
 * (set it up by scanning and typing a code, turn it off with a current code while not required) or a GitHub account
 * (user decision 2026-12-20; linked, checked and unlinked through GitHub, {@code AdminGithubSignInController}). One
 * replaces the other, and changing needs the current one first: a current OTP code before linking GitHub, the linked
 * GitHub account before setting OTP up, unlinking or linking another. A lost phone or GitHub account is a reset by a
 * super administrator (no recovery codes).
 */
@AdminMenu("dashboard")
@AdminPage
public class AdminOtpController {

    private final OtpCredentials credentials;
    private final OtpEnrollment enrollment;
    private final OtpAccounts accounts;
    private final OtpPolicy policy;
    private final GithubAccounts github;
    private final GithubFlows flows;
    private final GithubSecondFactor secondFactor;

    public AdminOtpController(OtpCredentials credentials, OtpEnrollment enrollment, OtpAccounts accounts, OtpPolicy policy,
                              GithubAccounts github, GithubFlows flows, GithubSecondFactor secondFactor) {
        this.credentials = credentials;
        this.enrollment = enrollment;
        this.accounts = accounts;
        this.policy = policy;
        this.github = github;
        this.flows = flows;
        this.secondFactor = secondFactor;
    }

    @GetMapping(value = "/admin/otp", produces = MediaType.TEXT_HTML_VALUE)
    public String page(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                       @RequestParam(required = false, name = "github") String problem, HttpServletRequest request,
                       Model model) {
        model.addAttribute("githubError", AdminGithubSignInController.SettingsProblem.message(problem));
        return view(principal, request, model);
    }

    /** Links a GitHub account instead of OTP: with OTP set up, its current code first. */
    @PostMapping("/admin/otp/github")
    public String linkGithub(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                             @RequestParam(defaultValue = "") String code, HttpServletRequest request, Model model) {
        if (!github.available() || secondFactor.linked(principal.getUserId())) {
            return "redirect:/admin/otp";
        }
        if (credentials.enrolled(principal.getUserId())
                && credentials.verify(principal.getUserId(), code) == OtpCredentials.Result.WRONG) {
            model.addAttribute("switchError", OtpAccounts.WRONG_CODE);
            return view(principal, request, model);
        }
        return flows.start(request, GithubFlows.Purpose.LINK, principal.getUserId(), model);
    }

    /** Proves the linked GitHub account, then unlinks it, allows setting OTP up, or links another ({@code then}). */
    @PostMapping("/admin/otp/github/confirm")
    public String confirmGithub(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                                @RequestParam(defaultValue = "") String then, HttpServletRequest request,
                                Model model) {
        var purpose = switch (then) {
            case "unlink" -> GithubFlows.Purpose.UNLINK;
            case "otp" -> GithubFlows.Purpose.SWITCH_TO_OTP;
            case "relink" -> GithubFlows.Purpose.RELINK;
            default -> null;
        };
        if (purpose == null || !github.available() || !secondFactor.linked(principal.getUserId())) {
            return "redirect:/admin/otp";
        }
        return flows.start(request, purpose, principal.getUserId(), model);
    }

    @PostMapping("/admin/otp")
    public String enable(@AuthenticationPrincipal DatabaseUserPrincipal principal, @RequestParam(defaultValue = "") String code,
                         HttpServletRequest request, Model model) {
        var secret = enrollment.secret(request, principal.getUserId());
        if (secret.isEmpty() || credentials.enrolled(principal.getUserId()) || !mayEnrollOtp(principal, request)) {
            return "redirect:/admin/otp";
        }
        if (!accounts.enable(secret.get(), code)) {
            model.addAttribute("wrong", true);
            return view(principal, request, model);
        }
        enrollment.finish(request);
        flows.endOtpSwitch(request);
        return "redirect:/admin/otp";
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

    /** OTP may be set up when GitHub is not linked, or the linked account was just proven. */
    private boolean mayEnrollOtp(DatabaseUserPrincipal principal, HttpServletRequest request) {
        return !secondFactor.linked(principal.getUserId()) || flows.otpSwitchAllowed(request, principal.getUserId());
    }

    private String view(DatabaseUserPrincipal principal, HttpServletRequest request, Model model) {
        boolean enabled = credentials.enrolled(principal.getUserId());
        var githubLogin = secondFactor.linkedLogin(principal.getUserId());
        model.addAttribute("enabled", enabled);
        model.addAttribute("githubLogin", githubLogin);
        model.addAttribute("githubAvailable", github.available());
        // How to set the server up (OTP key, GitHub app) is for a super administrator; the others are told whom to ask.
        model.addAttribute("superAdmin", principal.getAuthorities().stream()
                .anyMatch(granted -> AdminRole.SUPER_ADMIN.authority().equals(granted.getAuthority())));
        if (!github.available()) {
            model.addAttribute("githubCallback", flows.callback(request));
            model.addAttribute("siteUrl", ServletUriComponentsBuilder.fromContextPath(request).build().toUriString());
        }
        model.addAttribute("required", policy.requiredFor(principal.getAdminUserId()));
        model.addAttribute("available", enrollment.available());
        if (!enabled && enrollment.available() && mayEnrollOtp(principal, request)) {
            model.addAttribute("enrollment", enrollment.start(request, principal.getUserId(), principal.getUsername()));
        }
        return "admin/otp";
    }
}
