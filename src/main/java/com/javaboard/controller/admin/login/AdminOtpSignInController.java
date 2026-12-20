package com.javaboard.controller.admin.login;

import com.javaboard.security.github.GithubAccounts;
import com.javaboard.security.github.GithubSecondFactor;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.AccountKind;
import com.javaboard.security.otp.OtpAccounts;
import com.javaboard.security.otp.OtpCredentials;
import com.javaboard.security.otp.OtpEnrollment;
import com.javaboard.security.otp.OtpSignIn;
import com.javaboard.security.otp.OtpSignInAttempts;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.io.IOException;
import java.util.Optional;

/**
 * The OTP step of the administrators' sign-in ({@link OtpSignIn}): {@code /admin/login/otp} takes the code from the
 * app; {@code /admin/login/otp-setup} sets OTP up first when it is required and the account has none. Without a waiting sign-in both go back to the login page.
 */
@AdminPage
public class AdminOtpSignInController {

    private static final AccountKind KIND = AccountKind.ADMINISTRATOR;

    private final OtpSignIn signIn;
    private final OtpSignInAttempts attempts;
    private final OtpCredentials credentials;
    private final OtpEnrollment enrollment;
    private final OtpAccounts accounts;
    private final GithubAccounts github;
    private final GithubSecondFactor secondFactor;

    public AdminOtpSignInController(OtpSignIn signIn, OtpSignInAttempts attempts, OtpCredentials credentials,
                                    OtpEnrollment enrollment, OtpAccounts accounts, GithubAccounts github,
                                    GithubSecondFactor secondFactor) {
        this.github = github;
        this.secondFactor = secondFactor;
        this.signIn = signIn;
        this.attempts = attempts;
        this.credentials = credentials;
        this.enrollment = enrollment;
        this.accounts = accounts;
    }

    @GetMapping(value = "/admin/login/otp", produces = MediaType.TEXT_HTML_VALUE)
    public String codePage(HttpServletRequest request, Model model) {
        var pending = signIn.pending(request);
        if (pending.isEmpty()) {
            return "redirect:" + KIND.loginPage();
        }
        long userId = pending.get().principal().getUserId();
        if (secondFactor.linked(userId)) {
            return AdminGithubSignInController.githubStep(model, userId, github, secondFactor);
        }
        if (!credentials.enrolled(userId)) {
            return "redirect:" + KIND.otpSetupPage();
        }
        model.addAttribute("available", enrollment.available());
        return "admin/otp-login";
    }

    @PostMapping("/admin/login/otp")
    public String checkCode(@RequestParam(defaultValue = "") String code, HttpServletRequest request,
                            HttpServletResponse response, Model model) throws IOException, ServletException {
        var pending = signIn.pending(request);
        if (pending.isEmpty()) {
            return "redirect:" + KIND.loginPage();
        }
        var locked = attempts.lockedMinutes(request, pending.get());
        if (locked.isPresent()) {
            return "redirect:" + KIND.lockedUrl(locked.get());
        }
        var result = credentials.verify(pending.get().principal().getUserId(), code);
        if (result == OtpCredentials.Result.WRONG) {
            if (!attempts.wrongCode(request, pending.get())) {
                return "redirect:" + KIND.failureUrl();
            }
            model.addAttribute("available", enrollment.available());
            model.addAttribute("wrong", true);
            return "admin/otp-login";
        }
        signIn.complete(request, response, pending.get(), "otp=code", Optional.empty());
        return null;
    }

    @GetMapping(value = "/admin/login/otp-setup", produces = MediaType.TEXT_HTML_VALUE)
    public String setupPage(@RequestParam(required = false, name = "github") String problem, HttpServletRequest request,
                            Model model) {
        var pending = signIn.pending(request);
        if (pending.isEmpty()) {
            return "redirect:" + KIND.loginPage();
        }
        long userId = pending.get().principal().getUserId();
        if (credentials.enrolled(userId) || secondFactor.linked(userId)) {
            return "redirect:" + KIND.otpPage();
        }
        model.addAttribute("githubError", AdminGithubSignInController.SettingsProblem.message(problem));
        return setupView(request, pending.get(), model);
    }

    @PostMapping("/admin/login/otp-setup")
    public String setUp(@RequestParam(defaultValue = "") String code, HttpServletRequest request,
                        HttpServletResponse response, Model model) throws IOException, ServletException {
        var pending = signIn.pending(request);
        if (pending.isEmpty()) {
            return "redirect:" + KIND.loginPage();
        }
        var secret = enrollment.secret(request, pending.get().principal().getUserId());
        if (secret.isEmpty() || credentials.enrolled(pending.get().principal().getUserId())
                || secondFactor.linked(pending.get().principal().getUserId())) {
            return "redirect:" + KIND.otpSetupPage();
        }
        var locked = attempts.lockedMinutes(request, pending.get());
        if (locked.isPresent()) {
            return "redirect:" + KIND.lockedUrl(locked.get());
        }
        // Audited as the administrator setting it up, who is signed in only once it is saved.
        signIn.actAs(pending.get());
        if (!accounts.enable(secret.get(), code)) {
            signIn.stopActing();
            if (!attempts.wrongCode(request, pending.get())) {
                return "redirect:" + KIND.failureUrl();
            }
            model.addAttribute("wrong", true);
            return setupView(request, signIn.pending(request).orElseThrow(), model);
        }
        enrollment.finish(request);
        signIn.complete(request, response, pending.get(), "otp=setup", Optional.empty());
        return null;
    }

    private String setupView(HttpServletRequest request, OtpSignIn.Pending pending, Model model) {
        model.addAttribute("available", enrollment.available());
        model.addAttribute("githubAvailable", github.available());
        if (enrollment.available()) {
            model.addAttribute("enrollment", enrollment.start(request, pending.principal().getUserId(),
                    pending.principal().getUsername()));
        }
        return "admin/otp-setup";
    }
}
