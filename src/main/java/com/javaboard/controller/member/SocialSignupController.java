package com.javaboard.controller.member;

import com.javaboard.controller.FormErrors;
import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.member.SocialLinkForm;
import com.javaboard.dto.member.SocialSignupForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.SecurityFailureAuditor;
import com.javaboard.security.social.SocialLoginHandler;
import com.javaboard.security.social.SocialProfile;
import com.javaboard.security.social.SocialProviders;
import com.javaboard.security.social.SocialSession;
import com.javaboard.service.member.MemberEmailCheck;
import com.javaboard.service.member.MemberSocialService;
import com.javaboard.service.member.SocialLinkConfirmService;
import com.javaboard.service.restriction.SiteRestrictions;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

/**
 * The pages that finish an SNS sign-in the provider's answer could not finish alone ({@link SocialLoginHandler}):
 * sign-up details ({@code templates/register-social.html}) and linking to the existing account with the same email
 * ({@code templates/login-social-link.html}). Both need the SNS account waiting in the session; without it (expired,
 * or opened directly) they go back to the login page. The member app asks the same on its own screens
 * ({@code AppSocialSignupController}).
 */
@SitePage
public class SocialSignupController {

    /** Back to the login page when the waiting SNS account is gone. */
    static final String EXPIRED = "redirect:/login?error=social-expired";
    /** While signing up is closed: the sign-up page says so. */
    private static final String CLOSED = "redirect:/register";
    private static final String SIGNUP_VIEW = "register-social";
    private static final String LINK_VIEW = "login-social-link";

    private final MemberSocialService memberSocialService;
    private final SocialLinkConfirmService linkConfirmService;
    private final SocialLoginHandler socialLoginHandler;
    private final SocialProviders providers;
    private final MemberEmailCheck emailCheck;
    private final SiteRestrictions restrictions;

    public SocialSignupController(MemberSocialService memberSocialService, SocialLinkConfirmService linkConfirmService,
                                  SocialLoginHandler socialLoginHandler, SocialProviders providers,
                                  MemberEmailCheck emailCheck, SiteRestrictions restrictions) {
        this.restrictions = restrictions;
        this.emailCheck = emailCheck;
        this.memberSocialService = memberSocialService;
        this.linkConfirmService = linkConfirmService;
        this.socialLoginHandler = socialLoginHandler;
        this.providers = providers;
    }

    @GetMapping(SocialLoginHandler.SIGNUP_PAGE)
    public String signupPage(HttpServletRequest request, Model model) {
        if (restrictions.signupClosed()) {
            return CLOSED;
        }
        var profile = SocialSession.pending(request);
        if (profile.isEmpty()) {
            return EXPIRED;
        }
        model.addAttribute("form", memberSocialService.suggestedForm(profile.get()));
        return showSignup(profile.get(), model);
    }

    @PostMapping(SocialLoginHandler.SIGNUP_PAGE)
    public String signup(@Valid @ModelAttribute("form") SocialSignupForm form, BindingResult result, Model model,
                         HttpServletRequest request, HttpServletResponse response) {
        if (restrictions.signupClosed()) {
            return CLOSED;
        }
        var profile = SocialSession.pending(request);
        if (profile.isEmpty()) {
            return EXPIRED;
        }
        if (result.hasErrors()) {
            return showSignup(profile.get(), model);
        }
        try {
            emailCheck.requireTakesMail(profile.get(), form.getEmail());
            var member = memberSocialService.register(profile.get(), form);
            return "redirect:" + socialLoginHandler.signIn(request, response, member.getId(), profile.get());
        } catch (BusinessException e) {
            FormErrors.reject(result, e);
            return showSignup(profile.get(), model);
        }
    }

    @GetMapping(SocialLoginHandler.LINK_PAGE)
    public String linkPage(HttpServletRequest request, Model model) {
        var profile = SocialSession.pending(request);
        if (profile.isEmpty()) {
            return EXPIRED;
        }
        model.addAttribute("form", new SocialLinkForm());
        return showLink(profile.get(), model);
    }

    @PostMapping(SocialLoginHandler.LINK_PAGE)
    public String link(@Valid @ModelAttribute("form") SocialLinkForm form, BindingResult result, Model model,
                       HttpServletRequest request, HttpServletResponse response) {
        var profile = SocialSession.pending(request);
        if (profile.isEmpty()) {
            return EXPIRED;
        }
        if (result.hasErrors()) {
            return showLink(profile.get(), model);
        }
        try {
            var userId = linkConfirmService.confirm(profile.get(), form.getPassword(), SocialLinkConfirmService.PATH,
                    request.getRemoteAddr(), SecurityFailureAuditor.userAgent(request));
            return "redirect:" + socialLoginHandler.signIn(request, response, userId, profile.get());
        } catch (BusinessException e) {
            FormErrors.reject(result, e);
            return showLink(profile.get(), model);
        }
    }

    /** Drops the waiting SNS account (the member decided not to continue). */
    @PostMapping("/login/social/cancel")
    public String cancel(HttpServletRequest request) {
        SocialSession.clearPending(request);
        return "redirect:/login";
    }

    private String showSignup(SocialProfile profile, Model model) {
        model.addAttribute("provider", providers.find(profile.provider()).orElseThrow());
        return SIGNUP_VIEW;
    }

    private String showLink(SocialProfile profile, Model model) {
        var candidate = linkConfirmService.candidate(profile);
        if (candidate.isEmpty()) {
            // The account with that email is gone (or changed its email): sign up instead.
            return "redirect:" + SocialLoginHandler.SIGNUP_PAGE;
        }
        model.addAttribute("provider", providers.find(profile.provider()).orElseThrow());
        model.addAttribute("candidate", candidate.get());
        return LINK_VIEW;
    }
}
