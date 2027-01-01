package com.javaboard.controller.member;

import com.javaboard.controller.site.SitePage;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.ReauthRequired;
import com.javaboard.security.ReauthTarget;
import com.javaboard.security.social.SocialLoginHandler;
import com.javaboard.security.social.SocialProviders;
import com.javaboard.security.social.SocialSession;
import com.javaboard.security.social.SocialStart;
import com.javaboard.service.member.MemberSocialService;
import com.javaboard.service.member.SocialAccountQueryService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * The row "SNS 연동" of 내 정보 ({@link MyInfoPage}): linking and unlinking SNS accounts. Linking sends the member to the
 * provider, which asks them to sign in there again ({@link SocialSession#asksAgain}), through a page of this site
 * ({@link SocialStart}); the answer comes back to {@link SocialLoginHandler}, which
 * links it and returns to the page. Results show there as {@code ?linked} or {@code ?unlinked}, a refusal in the row as
 * {@code socialError=<code>}.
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
            return refused("unavailable");
        }
        SocialSession.requestLink(request, principal.getUserId(), enabled.get().id());
        return SocialStart.page(model, enabled.get().id());
    }

    @PostMapping("/{provider}/unlink")
    public String unlink(@AuthenticationPrincipal DatabaseUserPrincipal principal, @PathVariable String provider) {
        try {
            memberSocialService.unlink(principal.getUserId(), provider);
        } catch (BusinessException e) {
            return refused(MemberSocialService.LAST_SIGN_IN_METHOD.equals(e.getMessage()) ? "last" : "notlinked");
        }
        return "redirect:" + ReauthTarget.PAGE + "?unlinked";
    }

    private static String refused(String code) {
        return "redirect:" + SocialLoginHandler.LINKS.path("socialError=" + code);
    }

    /** The providers with the member's links ({@code socialLinks}). */
    @Component
    static class Section implements MyInfoSection {

        private final SocialAccountQueryService socialAccounts;

        Section(SocialAccountQueryService socialAccounts) {
            this.socialAccounts = socialAccounts;
        }

        @Override
        public void show(Long userId, Model model) {
            model.addAttribute("socialLinks", socialAccounts.links(userId));
        }
    }
}
