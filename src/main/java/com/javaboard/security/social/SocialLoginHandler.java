package com.javaboard.security.social;

import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.ReauthSession;
import com.javaboard.security.ReauthTarget;
import com.javaboard.service.member.reauth.ReauthService;
import com.javaboard.security.LandingPageSuccessHandler;
import com.javaboard.security.SessionSignIn;
import com.javaboard.security.SignedInWith;
import com.javaboard.security.app.AppHandoff;
import com.javaboard.service.member.MemberSocialService;
import com.javaboard.service.member.connect.SocialConnectMails;
import com.javaboard.service.member.connect.SocialConnectService;
import com.javaboard.service.restriction.SiteRestrictions;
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
import java.util.Optional;

/**
 * What happens when an SNS provider sends the browser back. The provider's sign-in never gets into the session
 * (SecurityConfig keeps it for the request alone): the browser is either signed in as the linked member (like a form
 * login) or left signed out with the SNS account waiting ({@link SocialSession}) for one of the next pages.
 * <ul>
 *   <li>a member confirming who they are (본인 재확인): it counts when the SNS account is linked to them, and they
 *   stay signed in;</li>
 *   <li>a member linking from their page: the SNS account is linked, the member stays signed in;</li>
 *   <li>someone who came through a mailed link (연결 메일, {@link SocialConnectService}): the SNS account takes the place of the
 *   ones linked before, and they are signed in;</li>
 *   <li>linked: sign in, unless the account is not ACTIVE or is an administrator ({@code /login?error=social-unavailable});
 *   from the sign-up page's button, a page first says that the account is a member's already and asks to sign in;</li>
 *   <li>an account has the same email: the link page asks for its password;</li>
 *   <li>new: the sign-up page, filled with what the provider shared, asks for the required agreements.</li>
 * </ul>
 * A provider error or a cancelled sign-in goes back to the login page ({@code ?error=social}), or to the member's page
 * when they were linking. An SNS sign-in or link the member app started ({@link AppHandoff}) goes straight to the app's
 * address instead of any of these pages: with a one-time code for a member, with a ticket for an account the app itself
 * signs up or links, or with the reason it failed. That browser is the phone's own, so a member signed in on the site
 * in it stays signed in.
 */
@Component
public class SocialLoginHandler implements AuthenticationSuccessHandler, AuthenticationFailureHandler {

    public static final String SIGNUP_PAGE = "/register/social";
    /** Says that the SNS account of someone signing up is a member's already, and signs in as that member. */
    public static final String MEMBER_PAGE = "/register/social/member";
    public static final String LINK_PAGE = "/login/social/link";
    /** Where SNS links are made and their results show: the row "SNS 연동" of 내 정보. */
    public static final ReauthTarget LINKS = ReauthTarget.SOCIAL;
    /** The sign-up page, which only tells why while signing up is closed ({@link SiteRestrictions}). */
    static final String SIGNUP_CLOSED_PAGE = "/register";
    static final String FAILED = "/login?error=social";
    static final String UNAVAILABLE = "/login?error=social-unavailable";
    private static final Logger log = LoggerFactory.getLogger(SocialLoginHandler.class);

    private final SocialProviders providers;
    private final MemberSocialService memberSocialService;
    private final SessionSignIn sessionSignIn;
    private final SocialSignInRecorder signIns;
    private final AppHandoff appHandoff;
    private final ReauthService reauthService;
    private final SocialSignupWait signupWait;
    private final SiteRestrictions restrictions;
    private final SocialConnectService connects;
    private final RedirectStrategy redirects = new DefaultRedirectStrategy();

    public SocialLoginHandler(SocialProviders providers, MemberSocialService memberSocialService,
                              SessionSignIn sessionSignIn, SocialSignInRecorder signIns,
                              AppHandoff appHandoff, ReauthService reauthService,
                              SocialSignupWait signupWait, SiteRestrictions restrictions,
                              SocialConnectService connects) {
        this.connects = connects;
        this.restrictions = restrictions;
        this.reauthService = reauthService;
        this.signupWait = signupWait;
        this.providers = providers;
        this.memberSocialService = memberSocialService;
        this.sessionSignIn = sessionSignIn;
        this.signIns = signIns;
        this.appHandoff = appHandoff;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        var token = (OAuth2AuthenticationToken) authentication;
        var provider = providers.find(token.getAuthorizedClientRegistrationId()).orElseThrow();
        var profile = provider.revokesWithToken()
                ? provider.profile(token.getPrincipal()).withRevokeToken(SocialRevokeToken.of(request))
                : provider.profile(token.getPrincipal());
        var confirming = SocialSession.takeReauthRequest(request, provider.id());
        var linkingMember = SocialSession.takeLinkRequest(request, provider.id());
        var connecting = SocialSession.takeConnectRequest(request, provider.id());
        boolean forApp = confirming.isEmpty() && connecting.isEmpty()
                && (linkingMember.isPresent() ? appHandoff.linking(request) : appHandoff.active(request));
        if (forApp) {
            sessionSignIn.leaveAsItWas(request);
        } else {
            sessionSignIn.signOut(request, response);
        }
        if (profile.providerUserId() == null || profile.providerUserId().isBlank()) {
            log.warn("The {} sign-in answer had no user id", provider.id());
            redirects.sendRedirect(request, response, appHandoff.route(request, FAILED));
            return;
        }
        if (confirming.isPresent()) {
            redirects.sendRedirect(request, response, reauth(request, response, confirming.get(), profile));
            return;
        }
        if (linkingMember.isPresent()) {
            redirects.sendRedirect(request, response, link(request, response, linkingMember.get(), profile));
            return;
        }
        if (connecting.isPresent()) {
            redirects.sendRedirect(request, response, connect(request, response, connecting.get(), profile));
            return;
        }
        var resolution = memberSocialService.resolve(profile);
        redirects.sendRedirect(request, response, forApp ? toApp(request, resolution, profile)
                : toSite(request, response, resolution, profile));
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
        if (SocialSession.takeConnectRequest(request, registrationId).isPresent()) {
            redirects.sendRedirect(request, response, SocialConnectMails.PATH + "?error=failed");
            return;
        }
        var linking = SocialSession.takeLinkRequest(request, registrationId).isPresent();
        var failedLink = LINKS.path("socialError=failed");
        redirects.sendRedirect(request, response, !linking ? appHandoff.route(request, FAILED)
                : appHandoff.linking(request) ? appHandoff.routeLink(request, failedLink) : failedLink);
    }

    /** The page of the site a web sign-in goes on to. */
    private String toSite(HttpServletRequest request, HttpServletResponse response,
                          MemberSocialService.Resolution resolution, SocialProfile profile) {
        boolean joining = SocialSession.takeJoin(request);
        if (resolution.outcome() == MemberSocialService.Outcome.LINKED) {
            if (joining && signingIn(resolution.userId()).isPresent()) {
                SocialSession.hold(request, profile, signupWait.duration());
                return MEMBER_PAGE;
            }
            return signIn(request, response, resolution.userId(), profile);
        }
        if (resolution.outcome() == MemberSocialService.Outcome.NEW && restrictions.signupClosed()) {
            return SIGNUP_CLOSED_PAGE;
        }
        SocialSession.hold(request, profile, signupWait.duration());
        // Every new member signs up on the page, which asks for the required agreements.
        return resolution.outcome() == MemberSocialService.Outcome.NEW ? SIGNUP_PAGE : LINK_PAGE;
    }

    /**
     * Signs the browser in as the member through the SNS account and records it like a form sign-in; returns where to
     * go next. Shared with the sign-up and link pages, which finish an SNS sign-in.
     */
    public String signIn(HttpServletRequest request, HttpServletResponse response, Long userId, SocialProfile profile) {
        var member = signingIn(userId);
        if (member.isEmpty()) {
            return UNAVAILABLE;
        }
        // First: it gives the session its usual length back, which signing in may make longer ("로그인 유지").
        SocialSession.clearPending(request);
        sessionSignIn.signIn(request, response, member.get());
        SignedInWith.remember(request, profile.provider());
        signIns.record(request, member.get(), profile, false);
        return LandingPageSuccessHandler.takeReturn(request).orElse(LandingPageSuccessHandler.MEMBER_HOME);
    }

    /**
     * The app's address for its SNS sign-in; the browser stays signed out. A new account, or one whose email an account
     * already has, goes on in the app, which asks what the sign-up and link pages ask.
     */
    private String toApp(HttpServletRequest request, MemberSocialService.Resolution resolution, SocialProfile profile) {
        if (resolution.outcome() != MemberSocialService.Outcome.LINKED) {
            return appHandoff.signUp(request, profile);
        }
        var member = signingIn(resolution.userId());
        if (member.isEmpty()) {
            return appHandoff.route(request, UNAVAILABLE);
        }
        signIns.record(request, member.get(), profile, true);
        return appHandoff.finish(request, resolution.userId(), profile.provider());
    }

    /** The account while it may sign in through SNS: an ACTIVE member, never an administrator only. */
    private Optional<DatabaseUserPrincipal> signingIn(Long userId) {
        return sessionSignIn.memberPrincipal(userId)
                .filter(principal -> principal.isEnabled() && principal.getAdminUserId() == null);
    }

    private String link(HttpServletRequest request, HttpServletResponse response, Long userId, SocialProfile profile) {
        String result;
        try {
            memberSocialService.link(userId, profile);
            result = ReauthTarget.PAGE + "?linked";
        } catch (BusinessException e) {
            result = LINKS.path("socialError=" + (MemberSocialService.IDENTITY_TAKEN.equals(e.getMessage()) ? "taken" : "linked"));
        }
        // Linked from the app: its browser goes back to the app.
        if (appHandoff.linking(request)) {
            return appHandoff.routeLink(request, result);
        }
        return backToMember(request, response, userId) ? result : UNAVAILABLE;
    }

    /**
     * The browser came from the page of a mailed link (연결 메일): the SNS account is connected in place of the ones before
     * and the member is signed in with it. Otherwise the page says why; it keeps the link, which still works.
     */
    private String connect(HttpServletRequest request, HttpServletResponse response, Long mailId, SocialProfile profile) {
        try {
            var userId = connects.connect(mailId, profile);
            SocialSession.clearConnect(request);
            var next = signIn(request, response, userId, profile);
            return UNAVAILABLE.equals(next) ? next : ReauthTarget.PAGE + "?linked";
        } catch (BusinessException e) {
            return SocialConnectMails.PATH + (MemberSocialService.IDENTITY_TAKEN.equals(e.getMessage()) ? "?error=taken"
                    : "email".equals(e.getField()) ? "?error=email" : "");
        }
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
        memberSocialService.recordSignIn(profile);
        ReauthSession.confirm(request, userId);
        return ReauthSession.target(request).path();
    }

    /** Signs the browser back in as the member (the provider's sign-in replaced it for this request). */
    private boolean backToMember(HttpServletRequest request, HttpServletResponse response, Long userId) {
        var principal = sessionSignIn.memberPrincipal(userId).filter(DatabaseUserPrincipal::isEnabled);
        principal.ifPresent(found -> sessionSignIn.signBackIn(request, response, found));
        return principal.isPresent();
    }
}
