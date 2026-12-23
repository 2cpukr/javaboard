package com.javaboard.controller.member;

import com.javaboard.controller.FormErrors;
import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.member.OptionalConsentForm;
import com.javaboard.dto.member.BioForm;
import com.javaboard.dto.member.ProfileForm;
import com.javaboard.dto.member.SignatureForm;
import com.javaboard.dto.member.UsernameForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.ReauthRequired;
import com.javaboard.security.ReauthSession;
import com.javaboard.security.ReauthTarget;
import jakarta.servlet.http.HttpServletResponse;
import com.javaboard.security.SessionSignIn;
import com.javaboard.service.member.MemberConsentService;
import com.javaboard.service.member.MemberBioService;
import com.javaboard.service.app.UsernameChange;
import com.javaboard.service.member.MemberEmailCheck;
import com.javaboard.service.member.MemberSelfService;
import com.javaboard.service.member.verification.EmailVerificationService;
import com.javaboard.service.member.SocialAccountQueryService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

/**
 * The member's own page: 마이페이지 ({@code /my/profile}, {@code templates/my/home.html}) shows the account and
 * leads to 회원 정보 수정 and 회원 탈퇴 ({@link MyWithdrawController}) by buttons. 회원 정보 수정
 * ({@code /my/profile/edit}, {@code templates/my/profile.html}) opens only after the member confirms who they are once
 * more ({@link MyReauthPage}), and every change it makes needs that confirmation ({@link ReauthRequired}): the
 * profile, the profile text shown to others ({@link MemberBioService}), a username generated at SNS sign-up (once),
 * the optional agreements, SNS links ({@link MySocialController}) and the nickname icon ({@link MyIconController}).
 * Only signed-in members reach it ({@code MemberAuthorizationManager}).
 */
@SitePage
@RequestMapping("/my")
public class MyPageController {

    private static final String VIEW = "my/profile";
    private static final String HOME = "my/home";
    static final String EDIT = "/my/profile/edit";

    private final MemberSelfService memberSelfService;
    private final SocialAccountQueryService socialAccounts;
    private final SessionSignIn sessionSignIn;
    private final UsernameChange usernameChange;
    private final MemberConsentService consents;
    private final EmailVerificationService emailVerification;
    private final MyReauthPage reauthPage;
    private final MemberBioService bios;
    private final java.util.List<MyHomeSection> sections;
    private final MemberEmailCheck emailCheck;

    public MyPageController(MemberSelfService memberSelfService, SocialAccountQueryService socialAccounts,
                            SessionSignIn sessionSignIn, UsernameChange usernameChange, MemberConsentService consents,
                            EmailVerificationService emailVerification, MyReauthPage reauthPage, MemberBioService bios,
                            java.util.List<MyHomeSection> sections, MemberEmailCheck emailCheck) {
        this.emailCheck = emailCheck;
        this.sections = sections;
        this.bios = bios;
        this.reauthPage = reauthPage;
        this.emailVerification = emailVerification;
        this.memberSelfService = memberSelfService;
        this.socialAccounts = socialAccounts;
        this.sessionSignIn = sessionSignIn;
        this.usernameChange = usernameChange;
        this.consents = consents;
    }

    /** 마이페이지: the account at a glance and the buttons to its pages. */
    @GetMapping("/profile")
    public String home(@AuthenticationPrincipal DatabaseUserPrincipal principal, Model model) {
        model.addAttribute("profile", memberSelfService.profile(principal.getUserId()));
        model.addAttribute("emailVerificationPending", emailVerification.pending(principal.getUserId()));
        sections.forEach(section -> section.show(principal.getUserId(), model));
        return HOME;
    }

    /** 회원 정보 수정, behind the confirmation. */
    @GetMapping("/profile/edit")
    public String editPage(@AuthenticationPrincipal DatabaseUserPrincipal principal, Model model,
                           HttpServletRequest request) {
        return show(principal, model, request);
    }

    @ReauthRequired
    @PostMapping("/username")
    public String changeUsername(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                                 @Valid @ModelAttribute("usernameForm") UsernameForm form, BindingResult result, Model model,
                                 HttpServletRequest request, HttpServletResponse response) {
        if (!result.hasErrors()) {
            try {
                usernameChange.onWeb(principal.getUserId(), form.getUsername(), request.getSession().getId());
                // The session's sign-in carries the username; show the new one from now on.
                sessionSignIn.refresh(request, response, principal.getUserId());
                return "redirect:" + EDIT + "?usernameChanged";
            } catch (BusinessException e) {
                FormErrors.reject(result, e);
            }
        }
        return show(principal, model, request);
    }

    @ReauthRequired
    @PostMapping("/profile")
    public String updateProfile(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                                @Valid @ModelAttribute("form") ProfileForm form, BindingResult result, Model model,
                                HttpServletRequest request) {
        if (!result.hasErrors()) {
            try {
                emailCheck.requireTakesMail(principal.getUserId(), form.getEmail());
                memberSelfService.updateProfile(principal.getUserId(), form, userId -> ReauthSession.confirmed(request, userId));
                return "redirect:" + EDIT + "?updated";
            } catch (BusinessException e) {
                FormErrors.reject(result, e);
            }
        }
        return show(principal, model, request);
    }

    /** Saves the profile text and whether others see it (empty text is allowed and shows nothing). */
    @ReauthRequired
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
        return "redirect:" + EDIT + "?bioSaved#bio";
    }

    /** Saves the signature shown under the member's posts (empty text is allowed and shows nothing). */
    @ReauthRequired
    @PostMapping("/signature")
    public String updateSignature(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                                  @Valid @ModelAttribute("signatureForm") SignatureForm form, BindingResult result,
                                  Model model, HttpServletRequest request) {
        if (!bios.signaturesEnabled()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        if (result.hasErrors()) {
            return show(principal, model, request);
        }
        bios.saveSignature(principal.getUserId(), form);
        return "redirect:" + EDIT + "?signatureSaved#signature";
    }

    /**
     * Keeps the checked optional agreements and withdraws the unchecked ones, with the ways to receive marketing
     * information checked (no password: see the page; the page always sends the ways, none checked = none).
     */
    @ReauthRequired
    @PostMapping("/consents")
    public String updateConsents(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                                 @Valid @ModelAttribute OptionalConsentForm form, BindingResult result, Model model,
                                 HttpServletRequest request) {
        if (result.hasErrors()) {
            model.addAttribute("consentError", result.getAllErrors().getFirst().getDefaultMessage());
            return show(principal, model, request);
        }
        consents.updateOptional(principal.getUserId(), form.getAgreed(), form.getChannels());
        return "redirect:" + EDIT + "?consentsSaved#consents";
    }

    /**
     * The page with every form, or the confirmation in its place; a form that was just submitted keeps what was
     * entered and its errors.
     */
    private String show(DatabaseUserPrincipal principal, Model model, HttpServletRequest request) {
        if (!reauthPage.passed(principal, request, model, ReauthTarget.EDIT)) {
            return MyReauthPage.VIEW;
        }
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
        if (!model.containsAttribute("signatureForm") && bios.signaturesEnabled()) {
            model.addAttribute("signatureForm", bios.signatureForm(principal.getUserId()));
        }
        model.addAttribute("socialLinks", socialAccounts.links(principal.getUserId()));
        model.addAttribute("consents", consents.optional(principal.getUserId()));
        return VIEW;
    }
}
