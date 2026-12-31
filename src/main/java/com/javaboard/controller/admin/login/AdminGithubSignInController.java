package com.javaboard.controller.admin.login;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.AccountKind;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.github.GithubAccounts;
import com.javaboard.security.github.GithubFlows;
import com.javaboard.security.github.GithubFlows.Purpose;
import com.javaboard.security.github.GithubSecondFactor;
import com.javaboard.security.otp.OtpCredentials;
import com.javaboard.security.otp.OtpSignIn;
import com.javaboard.security.otp.OtpSignInAttempts;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.io.IOException;
import java.util.Optional;

/**
 * The GitHub trips of the administrators' second sign-in step ({@link GithubFlows}): {@code POST /admin/login/github}
 * leaves for GitHub from the sign-in step (a linked account, or linking one when a second step is required and the
 * account has none), and {@link GithubFlows#CALLBACK} is where every trip comes back, also those a signed-in
 * administrator started on the 2단계 인증 screen ({@code AdminOtpController}). Signing in finishes only when GitHub
 * names the linked account with its own two-factor sign-in on; a wrong account counts like a wrong OTP code.
 */
@AdminPage
public class AdminGithubSignInController {

    private static final AccountKind KIND = AccountKind.ADMINISTRATOR;
    static final String SETTINGS = "/admin/otp";

    private final OtpSignIn signIn;
    private final OtpSignInAttempts attempts;
    private final OtpCredentials credentials;
    private final GithubFlows flows;
    private final GithubAccounts github;
    private final GithubSecondFactor secondFactor;

    public AdminGithubSignInController(OtpSignIn signIn, OtpSignInAttempts attempts, OtpCredentials credentials,
                                       GithubFlows flows, GithubAccounts github,
                                       GithubSecondFactor secondFactor) {
        this.signIn = signIn;
        this.attempts = attempts;
        this.credentials = credentials;
        this.flows = flows;
        this.github = github;
        this.secondFactor = secondFactor;
    }

    @PostMapping(GithubFlows.START)
    public String start(HttpServletRequest request, Model model) {
        var pending = signIn.pending(request);
        if (pending.isEmpty() || !github.available()) {
            return "redirect:" + KIND.loginPage();
        }
        long userId = pending.get().principal().getUserId();
        Purpose purpose;
        if (secondFactor.linked(userId)) {
            purpose = Purpose.SIGN_IN;
        } else if (!credentials.enrolled(userId)) {
            purpose = Purpose.SET_UP_AT_SIGN_IN;
        } else {
            return "redirect:" + KIND.otpPage();
        }
        return flows.start(request, purpose, userId, model);
    }

    @GetMapping(GithubFlows.CALLBACK)
    public String back(@RequestParam(required = false) String code, @RequestParam(required = false) String state,
                       HttpServletRequest request, HttpServletResponse response, Model model)
            throws IOException, ServletException {
        var flow = flows.finish(request, state);
        if (flow.isEmpty()) {
            return "redirect:" + (signedIn().isPresent() ? SETTINGS : KIND.loginPage());
        }
        if (flow.get().purpose().signingIn()) {
            return signingIn(flow.get(), code, request, response, model);
        }
        return settings(flow.get(), code, request, model);
    }

    private String signingIn(GithubFlows.Flow flow, String code, HttpServletRequest request,
                             HttpServletResponse response, Model model) throws IOException, ServletException {
        var pending = signIn.pending(request).filter(found -> found.principal().getUserId() == flow.userId());
        if (pending.isEmpty()) {
            return "redirect:" + KIND.loginPage();
        }
        var locked = attempts.lockedMinutes(request, pending.get());
        if (locked.isPresent()) {
            return "redirect:" + KIND.lockedUrl(locked.get());
        }
        var account = github.account(code, flows.callback(request));
        if (flow.purpose() == Purpose.SIGN_IN) {
            if (account.isPresent() && secondFactor.matches(flow.userId(), account.get())) {
                signIn.complete(request, response, pending.get(), "otp=github", Optional.empty());
                return null;
            }
            String problem = account.isEmpty() ? GithubSecondFactor.FAILED
                    : !account.get().twoFactor() ? GithubSecondFactor.NO_TWO_FACTOR : GithubSecondFactor.OTHER_ACCOUNT;
            if (!attempts.wrongCode(request, pending.get())) {
                return "redirect:" + KIND.failureUrl();
            }
            model.addAttribute("githubError", problem);
            return githubStep(model, flow.userId());
        }
        // Setting the second step up at sign-in: audited as the administrator, who is signed in once it is linked.
        if (account.isEmpty() || secondFactor.linked(flow.userId()) || credentials.enrolled(flow.userId())) {
            return "redirect:" + KIND.otpSetupPage() + "?github=failed";
        }
        signIn.actAs(pending.get());
        try {
            secondFactor.link(account.get());
        } catch (BusinessException refused) {
            signIn.stopActing();
            return "redirect:" + KIND.otpSetupPage() + "?github=" + SettingsProblem.of(refused.getMessage());
        }
        signIn.complete(request, response, pending.get(), "otp=github-setup", Optional.empty());
        return null;
    }

    private String settings(GithubFlows.Flow flow, String code, HttpServletRequest request, Model model) {
        var me = signedIn().filter(principal -> principal.getUserId() == flow.userId());
        if (me.isEmpty()) {
            return "redirect:" + KIND.loginPage();
        }
        var account = github.account(code, flows.callback(request));
        if (account.isEmpty()) {
            return settingsWith("failed");
        }
        try {
            switch (flow.purpose()) {
                case LINK -> secondFactor.link(account.get());
                case UNLINK, SWITCH_TO_OTP, RELINK -> {
                    if (!secondFactor.matches(flow.userId(), account.get())) {
                        return settingsWith(account.get().twoFactor() ? "other" : "no-2fa");
                    }
                    if (flow.purpose() == Purpose.UNLINK) {
                        secondFactor.unlink();
                    } else if (flow.purpose() == Purpose.SWITCH_TO_OTP) {
                        flows.allowOtpSwitch(request, flow.userId());
                        return "redirect:" + SETTINGS;
                    } else {
                        return flows.start(request, Purpose.LINK, flow.userId(), model);
                    }
                }
                default -> {
                    return settingsWith("failed");
                }
            }
        } catch (BusinessException refused) {
            return settingsWith(SettingsProblem.of(refused.getMessage()));
        }
        return "redirect:" + SETTINGS;
    }

    /** The sign-in step page of an account with a linked GitHub account. */
    static String githubStep(Model model, long userId, GithubAccounts github, GithubSecondFactor secondFactor) {
        model.addAttribute("available", github.available());
        model.addAttribute("githubLogin", secondFactor.linkedLogin(userId));
        return "admin/github-login";
    }

    private String githubStep(Model model, long userId) {
        return githubStep(model, userId, github, secondFactor);
    }

    private static String settingsWith(String problem) {
        return "redirect:" + SETTINGS + "?github=" + problem;
    }

    private static Optional<DatabaseUserPrincipal> signedIn() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal principal
                && principal.getAdminUserId() != null ? Optional.of(principal) : Optional.empty();
    }

    /** The short names of the problems the screens show after a trip ({@code ?github=}). */
    public enum SettingsProblem {
        FAILED("failed", GithubSecondFactor.FAILED),
        NO_TWO_FACTOR("no-2fa", GithubSecondFactor.NO_TWO_FACTOR),
        TAKEN("taken", GithubSecondFactor.TAKEN),
        OTHER("other", GithubSecondFactor.OTHER_ACCOUNT),
        REQUIRED("required", GithubSecondFactor.REQUIRED);

        private final String name;
        private final String message;

        SettingsProblem(String name, String message) {
            this.name = name;
            this.message = message;
        }

        static String of(String message) {
            for (var problem : values()) {
                if (problem.message.equals(message)) {
                    return problem.name;
                }
            }
            return FAILED.name;
        }

        /** The message for {@code ?github=name}; null for anything else. */
        public static String message(String name) {
            for (var problem : values()) {
                if (problem.name.equals(name)) {
                    return problem.message;
                }
            }
            return null;
        }
    }
}
