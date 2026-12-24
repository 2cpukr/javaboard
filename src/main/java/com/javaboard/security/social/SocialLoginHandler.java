package com.javaboard.security.social;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.ReauthSession;
import com.javaboard.security.ReauthTarget;
import com.javaboard.service.member.reauth.ReauthService;
import com.javaboard.security.LandingPageSuccessHandler;
import com.javaboard.security.LastLoginSuccessHandler;
import com.javaboard.security.SessionSignIn;
import com.javaboard.security.app.AppHandoff;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.LastLoginService;
import com.javaboard.service.member.MemberSocialService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.web.DefaultRedirectStrategy;
import org.springframework.security.web.RedirectStrategy;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * What happens when an SNS provider sends the browser back. The provider's sign-in never stays in the session as it
 * is: the browser is either signed in as the linked member (like a form login) or left signed out with the SNS account
 * waiting ({@link SocialSession}) for one of the next pages.
 * <ul>
 *   <li>a member confirming who they are (본인 재확인): it counts when the SNS account is linked to them, and they
 *   stay signed in;</li>
 *   <li>a member linking from their page: the SNS account is linked, the member stays signed in;</li>
 *   <li>linked: sign in, unless the account is not ACTIVE or is an administrator ({@code /login?error=social-unavailable});</li>
 *   <li>an account has the same email: the link page asks for its password;</li>
 *   <li>new: the sign-up page, filled with what the provider shared, asks for the required agreements.</li>
 * </ul>
 * A provider error or a cancelled sign-in goes back to the login page ({@code ?error=social}), or to the member's page
 * when they were linking. An SNS sign-in or link the member app started ({@link AppHandoff}) takes the same steps but ends at
 * the app's address instead: with a one-time code rather than a web sign-in, or with the reason it failed.
 */
@Component
public class SocialLoginHandler implements AuthenticationSuccessHandler, AuthenticationFailureHandler {

    public static final String SIGNUP_PAGE = "/register/social";
    public static final String LINK_PAGE = "/login/social/link";
    /** Where SNS links are made and their results show: the row "SNS 연동" of 내 정보. */
    public static final ReauthTarget LINKS = ReauthTarget.SOCIAL;
    static final String FAILED = "/login?error=social";
    static final String UNAVAILABLE = "/login?error=social-unavailable";
    private static final Logger log = LoggerFactory.getLogger(SocialLoginHandler.class);

    private final SocialProviders providers;
    private final MemberSocialService memberSocialService;
    private final SessionSignIn sessionSignIn;
    private final LastLoginService lastLoginService;
    private final AuditRecorder auditRecorder;
    private final AppHandoff appHandoff;
    private final ReauthService reauthService;
    private final SocialSignupWait signupWait;
    private final RedirectStrategy redirects = new DefaultRedirectStrategy();

    public SocialLoginHandler(SocialProviders providers, MemberSocialService memberSocialService,
                              SessionSignIn sessionSignIn, LastLoginService lastLoginService, AuditRecorder auditRecorder,
                              AppHandoff appHandoff, ReauthService reauthService,
                              SocialSignupWait signupWait) {
        this.reauthService = reauthService;
        this.signupWait = signupWait;
        this.providers = providers;
        this.memberSocialService = memberSocialService;
        this.sessionSignIn = sessionSignIn;
        this.lastLoginService = lastLoginService;
        this.auditRecorder = auditRecorder;
        this.appHandoff = appHandoff;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        var token = (OAuth2AuthenticationToken) authentication;
        var provider = providers.find(token.getAuthorizedClientRegistrationId()).orElseThrow();
        var profile = provider.profile(token.getPrincipal());
        // Whatever follows, the provider's own sign-in must not stay in the session.
        sessionSignIn.signOut(request, response);
        if (profile.providerUserId() == null || profile.providerUserId().isBlank()) {
            log.warn("The {} sign-in answer had no user id", provider.id());
            redirects.sendRedirect(request, response, appHandoff.route(request, FAILED));
            return;
        }
        var confirming = SocialSession.takeReauthRequest(request, provider.id());
        if (confirming.isPresent()) {
            redirects.sendRedirect(request, response, reauth(request, response, confirming.get(), profile));
            return;
        }
        var linkingMember = SocialSession.takeLinkRequest(request, provider.id());
        if (linkingMember.isPresent()) {
            redirects.sendRedirect(request, response, link(request, response, linkingMember.get(), profile));
            return;
        }
        var resolution = memberSocialService.resolve(profile);
        switch (resolution.outcome()) {
            case LINKED -> redirects.sendRedirect(request, response, signIn(request, response, resolution.userId(), profile));
            case EMAIL_IN_USE -> {
                holdForSignUp(request, profile);
                redirects.sendRedirect(request, response, LINK_PAGE);
            }
            case NEW -> {
                // Every new member signs up on the page, which asks for the required agreements.
                holdForSignUp(request, profile);
                redirects.sendRedirect(request, response, SIGNUP_PAGE);
            }
        }
    }

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                        AuthenticationException exception) throws IOException {
        // A member who was linking is still signed in (the failed attempt did not replace their session's sign-in).
        var registrationId = request.getRequestURI().substring(request.getRequestURI().lastIndexOf('/') + 1);
        if (SocialSession.takeReauthRequest(request, registrationId).isPresent()) {
            redirects.sendRedirect(request, response, ReauthSession.target(request).path("reauthError=failed"));
            return;
        }
        var linking = SocialSession.takeLinkRequest(request, registrationId).isPresent();
        var failedLink = LINKS.path("socialError=failed");
        redirects.sendRedirect(request, response, !linking ? appHandoff.route(request, FAILED)
                : appHandoff.linking(request) ? appHandoff.routeLink(request, failedLink) : failedLink);
    }

    /**
     * Signs the browser in as the member through the SNS account and records it like a form sign-in; returns where to
     * go next. Shared with the sign-up and link pages, which finish an SNS sign-in. For the app's SNS sign-in the
     * browser stays signed out and goes to the app's address with a one-time code.
     */
    public String signIn(HttpServletRequest request, HttpServletResponse response, Long userId, SocialProfile profile) {
        var principal = sessionSignIn.memberPrincipal(userId).orElse(null);
        if (principal == null || !principal.isEnabled() || principal.getAdminUserId() != null) {
            return appHandoff.route(request, UNAVAILABLE);
        }
        var forApp = appHandoff.active(request);
        // First: it gives the session its usual length back, which signing in may make longer ("로그인 유지").
        SocialSession.clearPending(request);
        if (!forApp) {
            sessionSignIn.signIn(request, response, principal);
        }
        try {
            memberSocialService.recordSignIn(profile);
        } catch (RuntimeException e) {
            log.warn("Could not record the SNS sign-in time for user id {}", userId, e);
        }
        LastLoginSuccessHandler.record(lastLoginService, auditRecorder, request, principal,
                AuditAction.SOCIAL_LOGIN_SUCCESS, "provider=" + profile.provider() + (forApp ? ", client=app" : ""));
        return forApp ? appHandoff.finish(request, userId)
                : LandingPageSuccessHandler.takeReturn(request).orElse(LandingPageSuccessHandler.MEMBER_HOME);
    }

    private String link(HttpServletRequest request, HttpServletResponse response, Long userId, SocialProfile profile) {
        String result;
        try {
            memberSocialService.link(userId, profile);
            result = ReauthTarget.PAGE + "?linked";
        } catch (BusinessException e) {
            result = LINKS.path("socialError=" + (MemberSocialService.IDENTITY_TAKEN.equals(e.getMessage()) ? "taken" : "linked"));
        }
        // Linked from the app: its browser was never signed in and goes back to the app.
        if (appHandoff.linking(request)) {
            return appHandoff.routeLink(request, result);
        }
        return backToMember(request, response, userId) ? result : UNAVAILABLE;
    }

    /**
     * The member confirmed who they are by signing in again with an SNS account (본인 재확인): it counts only when
     * that SNS account is linked to them. Either way the browser goes back to their own sign-in and page.
     */
    private String reauth(HttpServletRequest request, HttpServletResponse response, Long userId, SocialProfile profile) {
        boolean confirmed = reauthService.linkedTo(userId, profile);
        if (!backToMember(request, response, userId)) {
            return UNAVAILABLE;
        }
        if (!confirmed) {
            return ReauthSession.target(request).path("reauthError=mismatch");
        }
        ReauthSession.confirm(request, userId);
        return ReauthSession.target(request).path();
    }

    /** Signs the browser back in as the member (the provider's sign-in replaced it for this request). */
    private boolean backToMember(HttpServletRequest request, HttpServletResponse response, Long userId) {
        var principal = sessionSignIn.memberPrincipal(userId).filter(DatabaseUserPrincipal::isEnabled);
        principal.ifPresent(found -> sessionSignIn.signIn(request, response, found));
        return principal.isPresent();
    }

    /** Keeps the SNS account for the sign-up or link page, and an app's sign-in mark as long. */
    private void holdForSignUp(HttpServletRequest request, SocialProfile profile) {
        var wait = signupWait.duration();
        SocialSession.hold(request, profile, wait);
        appHandoff.keep(request, wait);
    }
}
