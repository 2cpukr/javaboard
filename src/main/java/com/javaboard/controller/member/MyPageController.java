package com.javaboard.controller.member;

import com.javaboard.controller.FormErrors;
import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.member.OptionalConsentForm;
import com.javaboard.dto.member.BioForm;
import com.javaboard.dto.member.ProfileForm;
import com.javaboard.dto.member.UsernameForm;
import com.javaboard.dto.member.WithdrawForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.ReauthSession;
import com.javaboard.service.member.reauth.ReauthService;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.security.SessionSignIn;
import com.javaboard.service.member.MemberConsentService;
import com.javaboard.service.member.MemberBioService;
import com.javaboard.service.member.MemberSelfService;
import com.javaboard.service.member.verification.EmailVerificationService;
import com.javaboard.service.member.SocialAccountQueryService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

/**
 * The member's own page ({@code templates/my/profile.html}): change the profile, write the profile text shown to
 * others ({@link MemberBioService}), replace a username generated at SNS
 * sign-up (once), keep or withdraw the optional agreements, see and change SNS links ({@link MySocialController}), or
 * withdraw (which signs the member out and
 * ends the session). Only signed-in members reach it ({@code MemberAuthorizationManager}).
 */
@SitePage
@RequestMapping("/my")
public class MyPageController {

    private static final String VIEW = "my/profile";

    private final MemberSelfService memberSelfService;
    private final SocialAccountQueryService socialAccounts;
    private final SessionSignIn sessionSignIn;
    private final MemberConsentService consents;
    private final EmailVerificationService emailVerification;
    private final ReauthService reauth;
    private final DisplayTime displayTime;
    private final MemberBioService bios;

    public MyPageController(MemberSelfService memberSelfService, SocialAccountQueryService socialAccounts,
                            SessionSignIn sessionSignIn, MemberConsentService consents,
                            EmailVerificationService emailVerification, ReauthService reauth, DisplayTime displayTime,
                            MemberBioService bios) {
        this.bios = bios;
        this.reauth = reauth;
        this.displayTime = displayTime;
        this.emailVerification = emailVerification;
        this.memberSelfService = memberSelfService;
        this.socialAccounts = socialAccounts;
        this.sessionSignIn = sessionSignIn;
        this.consents = consents;
    }

    @GetMapping("/profile")
    public String profilePage(@AuthenticationPrincipal DatabaseUserPrincipal principal, Model model,
                              HttpServletRequest request) {
        return show(principal, model, request);
    }

    @PostMapping("/username")
    public String changeUsername(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                                 @Valid @ModelAttribute("usernameForm") UsernameForm form, BindingResult result, Model model,
                                 HttpServletRequest request, HttpServletResponse response) {
        if (!result.hasErrors()) {
            try {
                memberSelfService.changeUsername(principal.getUserId(), form.getUsername());
                // The session's sign-in carries the username; show the new one from now on.
                sessionSignIn.refresh(request, response, principal.getUserId());
                return "redirect:/my/profile?usernameChanged";
            } catch (BusinessException e) {
                FormErrors.reject(result, e);
            }
        }
        return show(principal, model, request);
    }

    @PostMapping("/profile")
    public String updateProfile(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                                @Valid @ModelAttribute("form") ProfileForm form, BindingResult result, Model model,
                                HttpServletRequest request) {
        if (!result.hasErrors()) {
            try {
                memberSelfService.updateProfile(principal.getUserId(), form, userId -> ReauthSession.confirmed(request, userId));
                return "redirect:/my/profile?updated";
            } catch (BusinessException e) {
                FormErrors.reject(result, e);
            }
        }
        return show(principal, model, request);
    }

    /** Saves the profile text and whether others see it (empty text is allowed and shows nothing). */
    @PostMapping("/bio")
    public String updateBio(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                            @Valid @ModelAttribute("bioForm") BioForm form, BindingResult result, Model model,
                            HttpServletRequest request) {
        if (!bios.enabled()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        if (result.hasErrors()) {
            return show(principal, model, request);
        }
        bios.save(principal.getUserId(), form);
        return "redirect:/my/profile?bioSaved#bio";
    }

    /** Keeps the checked optional agreements and withdraws the unchecked ones (no password: see the page). */
    @PostMapping("/consents")
    public String updateConsents(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                                 @Valid @ModelAttribute OptionalConsentForm form, BindingResult result, Model model,
                                 HttpServletRequest request) {
        if (result.hasErrors()) {
            return show(principal, model, request);
        }
        consents.updateOptional(principal.getUserId(), form.getAgreed());
        return "redirect:/my/profile?consentsSaved#consents";
    }

    @PostMapping("/withdraw")
    public String withdraw(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                           @Valid @ModelAttribute("withdrawForm") WithdrawForm form, BindingResult result, Model model,
                           Authentication authentication, HttpServletRequest request, HttpServletResponse response) {
        if (!result.hasErrors()) {
            try {
                memberSelfService.withdraw(principal.getUserId(), form, userId -> ReauthSession.confirmed(request, userId));
                // Signs out and ends the session (the session row is removed from the store).
                new SecurityContextLogoutHandler().logout(request, response, authentication);
                return "redirect:/login?withdrawn";
            } catch (BusinessException e) {
                FormErrors.reject(result, e);
            }
        }
        // The page opens the withdrawal dialog again to show the error.
        model.addAttribute("withdrawOpen", true);
        return show(principal, model, request);
    }

    /** The page with every form; a form that was just submitted keeps what was entered and its errors. */
    private String show(DatabaseUserPrincipal principal, Model model, HttpServletRequest request) {
        var profile = memberSelfService.profile(principal.getUserId());
        model.addAttribute("profile", profile);
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", new ProfileForm(profile.nickname(), profile.email()));
        }
        if (!model.containsAttribute("usernameForm")) {
            model.addAttribute("usernameForm", new UsernameForm());
        }
        if (!model.containsAttribute("bioForm") && bios.enabled()) {
            model.addAttribute("bioForm", bios.form(principal.getUserId()));
        }
        if (!model.containsAttribute("withdrawForm")) {
            model.addAttribute("withdrawForm", new WithdrawForm());
        }
        model.addAttribute("socialLinks", socialAccounts.links(principal.getUserId()));
        model.addAttribute("consents", consents.optional(principal.getUserId()));
        model.addAttribute("emailVerificationPending", emailVerification.pending(principal.getUserId()));
        if (!profile.hasPassword()) {
            model.addAttribute("reauth", reauth.options(principal.getUserId()));
            model.addAttribute("reauthUntil", ReauthSession.until(request, principal.getUserId()).map(displayTime::format).orElse(null));
        }
        return VIEW;
    }
}
