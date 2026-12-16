package com.javaboard.controller.member;

import com.javaboard.controller.site.SitePage;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.ReauthSession;
import com.javaboard.security.ReauthTarget;
import com.javaboard.security.SecurityFailureAuditor;
import com.javaboard.security.social.SocialLoginHandler;
import com.javaboard.security.social.SocialSession;
import com.javaboard.security.social.SocialStart;
import com.javaboard.service.member.reauth.PasswordReauth;
import com.javaboard.service.member.reauth.ReauthService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Confirming who you are once more (본인 재확인) before the member's account pages ({@link MyReauthPage}): with the
 * password ({@link PasswordReauth}), or for an account without one by signing in again with a linked SNS account (the
 * answer comes back to {@link SocialLoginHandler}) or typing a code mailed to the verified email
 * ({@link ReauthService}). Each form names the page that asked ({@code target}, {@link ReauthTarget}); the browser goes
 * back to it, with {@code ?reauthCodeSent} or {@code ?reauthError=<code>} while it is not done yet.
 */
@SitePage
@RequestMapping("/my/reauth")
public class MyReauthController {

    private final ReauthService reauth;
    private final PasswordReauth passwordReauth;

    public MyReauthController(ReauthService reauth, PasswordReauth passwordReauth) {
        this.reauth = reauth;
        this.passwordReauth = passwordReauth;
    }

    @PostMapping("/password")
    public String password(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                           @RequestParam(required = false) String password, @RequestParam(required = false) String target,
                           HttpServletRequest request, RedirectAttributes redirect) {
        var page = ReauthTarget.of(target);
        try {
            passwordReauth.confirm(principal.getUserId(), password, request.getRemoteAddr(),
                    SecurityFailureAuditor.userAgent(request));
        } catch (BusinessException e) {
            redirect.addFlashAttribute("reauthMessage", e.getMessage());
            return "redirect:" + page.path() + "#reauth";
        }
        ReauthSession.confirm(request, principal.getUserId());
        return "redirect:" + page.path();
    }

    @PostMapping("/sns/{provider}")
    public String sns(@AuthenticationPrincipal DatabaseUserPrincipal principal, @PathVariable String provider,
                      @RequestParam(required = false) String target, HttpServletRequest request, Model model) {
        var page = ReauthTarget.of(target);
        if (!reauth.options(principal.getUserId()).providers().contains(provider)) {
            return "redirect:" + page.path() + "?reauthError=unavailable#reauth";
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
        try {
            reauth.sendCode(principal.getUserId());
        } catch (BusinessException e) {
            return "redirect:" + page.path() + "?reauthError=" + (e.getStatus() == HttpStatus.TOO_MANY_REQUESTS ? "wait" : "noemail")
                    + "#reauth";
        }
        return "redirect:" + page.path() + "?reauthCodeSent#reauth";
    }

    @PostMapping("/email/confirm")
    public String confirmCode(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                              @RequestParam(required = false) String code, @RequestParam(required = false) String target,
                              HttpServletRequest request) {
        var page = ReauthTarget.of(target);
        try {
            reauth.confirmCode(principal.getUserId(), code);
        } catch (BusinessException e) {
            return "redirect:" + page.path() + "?reauthError=code#reauth";
        }
        ReauthSession.confirm(request, principal.getUserId());
        return "redirect:" + page.path();
    }
}
