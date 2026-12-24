package com.javaboard.controller.member;

import com.javaboard.controller.site.SitePage;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.ReauthRequiredInterceptor;
import com.javaboard.security.ReauthSession;
import com.javaboard.security.ReauthTarget;
import com.javaboard.security.social.SocialLoginHandler;
import com.javaboard.security.social.SocialSession;
import com.javaboard.security.social.SocialStart;
import com.javaboard.service.member.reauth.ReauthService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Confirming who you are once more (본인 재확인) for an account without a password, and only for one ({@link MyReauthPage}):
 * by signing in again with a linked SNS account (the answer comes back to {@link SocialLoginHandler}) or typing a code
 * mailed to the verified email ({@link ReauthService}). Each form names what was about to change ({@code target},
 * {@link ReauthTarget}); the browser goes back to it, with {@code reauthCodeSent} or {@code reauthError=<code>} while it
 * is not done yet. An account with a password types it with the change itself ({@link ReauthRequiredInterceptor}).
 */
@SitePage
@RequestMapping("/my/reauth")
public class MyReauthController {

    private final ReauthService reauth;

    public MyReauthController(ReauthService reauth) {
        this.reauth = reauth;
    }

    @PostMapping("/sns/{provider}")
    public String sns(@AuthenticationPrincipal DatabaseUserPrincipal principal, @PathVariable String provider,
                      @RequestParam(required = false) String target, HttpServletRequest request, Model model) {
        var page = ReauthTarget.of(target);
        var options = reauth.options(principal.getUserId());
        if (!options.required() || !options.providers().contains(provider)) {
            return refused(page, "unavailable");
        }
        // The SNS sign-in leaves the site; SocialLoginHandler sends the member back to this page.
        ReauthSession.rememberTarget(request, page);
        SocialSession.requestReauth(request, principal.getUserId(), provider);
        return SocialStart.page(model, provider);
    }

    @PostMapping("/email")
    public String sendCode(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                           @RequestParam(required = false) String target) {
        var page = ReauthTarget.of(target);
        if (!reauth.options(principal.getUserId()).required()) {
            return refused(page, "unavailable");
        }
        try {
            reauth.sendCode(principal.getUserId());
        } catch (BusinessException e) {
            return refused(page, e.getStatus() == HttpStatus.TOO_MANY_REQUESTS ? "wait" : "noemail");
        }
        return "redirect:" + page.path("reauthCodeSent");
    }

    @PostMapping("/email/confirm")
    public String confirmCode(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                              @RequestParam(required = false) String code, @RequestParam(required = false) String target,
                              HttpServletRequest request) {
        var page = ReauthTarget.of(target);
        if (!reauth.options(principal.getUserId()).required()) {
            return refused(page, "unavailable");
        }
        try {
            reauth.confirmCode(principal.getUserId(), code);
        } catch (BusinessException e) {
            return refused(page, "code");
        }
        ReauthSession.confirm(request, principal.getUserId());
        return "redirect:" + page.path();
    }

    private static String refused(ReauthTarget page, String code) {
        return "redirect:" + page.path("reauthError=" + code);
    }
}
