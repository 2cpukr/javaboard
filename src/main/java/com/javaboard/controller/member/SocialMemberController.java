package com.javaboard.controller.member;

import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.member.SocialMemberView;
import com.javaboard.security.social.SocialLoginHandler;
import com.javaboard.security.social.SocialProviders;
import com.javaboard.security.social.SocialSession;
import com.javaboard.service.member.MemberSocialService;
import com.javaboard.service.settings.DisplayTime;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;

/**
 * "이미 가입한 계정" ({@code templates/register-social-member.html}): someone pressed an SNS button of the sign-up page
 * and that SNS account is a member's already ({@link SocialLoginHandler}). They are told so and sign in by the button.
 * Like the sign-up page it needs the SNS account waiting in the session.
 */
@SitePage
public class SocialMemberController {

    private final MemberSocialService memberSocialService;
    private final SocialLoginHandler socialLoginHandler;
    private final SocialProviders providers;
    private final DisplayTime displayTime;

    public SocialMemberController(MemberSocialService memberSocialService, SocialLoginHandler socialLoginHandler,
                                  SocialProviders providers, DisplayTime displayTime) {
        this.memberSocialService = memberSocialService;
        this.socialLoginHandler = socialLoginHandler;
        this.providers = providers;
        this.displayTime = displayTime;
    }

    @GetMapping(SocialLoginHandler.MEMBER_PAGE)
    public String page(HttpServletRequest request, Model model) {
        var profile = SocialSession.pending(request);
        var member = profile.flatMap(memberSocialService::linkedMember);
        if (member.isEmpty()) {
            return SocialSignupController.EXPIRED;
        }
        model.addAttribute("provider", providers.find(profile.get().provider()).orElseThrow());
        model.addAttribute("member", new SocialMemberView(member.get().nickname(), displayTime.formatDate(member.get().joinedAt())));
        return "register-social-member";
    }

    @PostMapping(SocialLoginHandler.MEMBER_PAGE)
    public String signIn(HttpServletRequest request, HttpServletResponse response) {
        var profile = SocialSession.pending(request);
        var member = profile.flatMap(memberSocialService::linkedMember);
        if (member.isEmpty()) {
            return SocialSignupController.EXPIRED;
        }
        return "redirect:" + socialLoginHandler.signIn(request, response, member.get().userId(), profile.get());
    }
}
