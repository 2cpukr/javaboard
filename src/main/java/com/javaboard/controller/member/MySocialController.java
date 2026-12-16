package com.javaboard.controller.member;

import com.javaboard.controller.site.SitePage;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.ReauthRequired;
import com.javaboard.security.social.SocialLoginHandler;
import com.javaboard.security.social.SocialProviders;
import com.javaboard.security.social.SocialSession;
import com.javaboard.security.social.SocialStart;
import com.javaboard.service.member.MemberSocialService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * Linking and unlinking SNS accounts from the member's page. Linking sends the member to the provider through a page of this site ({@link SocialStart}); the answer
 * comes back to {@link SocialLoginHandler}, which links it and returns to the member's page. Results show there as
 * {@code ?linked}, {@code ?unlinked} or {@code ?socialError=<code>}.
 */
@SitePage
@ReauthRequired
@RequestMapping("/my/social")
public class MySocialController {

    private final MemberSocialService memberSocialService;
    private final SocialProviders providers;

    public MySocialController(MemberSocialService memberSocialService, SocialProviders providers) {
        this.memberSocialService = memberSocialService;
        this.providers = providers;
    }

    @PostMapping("/{provider}/link")
    public String link(@AuthenticationPrincipal DatabaseUserPrincipal principal, @PathVariable String provider,
                       HttpServletRequest request, Model model) {
        var enabled = providers.enabled().stream().filter(candidate -> candidate.id().equals(provider)).findFirst();
        if (enabled.isEmpty()) {
            return "redirect:" + SocialLoginHandler.MY_PAGE + "?socialError=unavailable";
        }
        SocialSession.requestLink(request, principal.getUserId(), enabled.get().id());
        return SocialStart.page(model, enabled.get().id());
    }

    @PostMapping("/{provider}/unlink")
    public String unlink(@AuthenticationPrincipal DatabaseUserPrincipal principal, @PathVariable String provider) {
        try {
            memberSocialService.unlink(principal.getUserId(), provider);
        } catch (BusinessException e) {
            var code = MemberSocialService.LAST_SIGN_IN_METHOD.equals(e.getMessage()) ? "last" : "notlinked";
            return "redirect:" + SocialLoginHandler.MY_PAGE + "?socialError=" + code;
        }
        return "redirect:" + SocialLoginHandler.MY_PAGE + "?unlinked";
    }
}
