package com.javaboard.controller.member;

import com.javaboard.controller.site.SitePage;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.ReauthSession;
import com.javaboard.security.social.SocialLoginHandler;
import com.javaboard.security.social.SocialSession;
import com.javaboard.service.member.reauth.ReauthService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Confirming who you are once more (본인 재확인, {@link ReauthService}) on the member's page, for an account without a
 * password before a new email, its first password or withdrawing: sign in again with a linked SNS account (the answer
 * comes back to {@link SocialLoginHandler}), or have a code mailed to the verified email and type it. Results show on
 * the page's {@code #reauth} box as {@code ?reauthed}, {@code ?reauthCodeSent} or {@code ?reauthError=<code>}.
 */
@SitePage
@RequestMapping("/my/reauth")
public class MyReauthController {

    private static final String PAGE = SocialLoginHandler.MY_PAGE;

    private final ReauthService reauth;

    public MyReauthController(ReauthService reauth) {
        this.reauth = reauth;
    }

    @PostMapping("/sns/{provider}")
    public String sns(@AuthenticationPrincipal DatabaseUserPrincipal principal, @PathVariable String provider,
                      HttpServletRequest request) {
        if (!reauth.options(principal.getUserId()).providers().contains(provider)) {
            return "redirect:" + PAGE + "?reauthError=unavailable#reauth";
        }
        SocialSession.requestReauth(request, principal.getUserId(), provider);
        return "redirect:/oauth2/authorization/" + provider;
    }

    @PostMapping("/email")
    public String sendCode(@AuthenticationPrincipal DatabaseUserPrincipal principal) {
        try {
            reauth.sendCode(principal.getUserId());
        } catch (BusinessException e) {
            return "redirect:" + PAGE + "?reauthError=" + (e.getStatus() == HttpStatus.TOO_MANY_REQUESTS ? "wait" : "noemail")
                    + "#reauth";
        }
        return "redirect:" + PAGE + "?reauthCodeSent#reauth";
    }

    @PostMapping("/email/confirm")
    public String confirmCode(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                              @RequestParam(required = false) String code, HttpServletRequest request) {
        try {
            reauth.confirmCode(principal.getUserId(), code);
        } catch (BusinessException e) {
            return "redirect:" + PAGE + "?reauthError=code#reauth";
        }
        ReauthSession.confirm(request, principal.getUserId());
        return "redirect:" + PAGE + "?reauthed#reauth";
    }
}
