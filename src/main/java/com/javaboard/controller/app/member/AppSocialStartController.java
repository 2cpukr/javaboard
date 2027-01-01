package com.javaboard.controller.app.member;

import com.javaboard.controller.site.SitePage;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.app.AppHandoff;
import com.javaboard.security.social.SocialProvider;
import com.javaboard.security.social.SocialProviders;
import com.javaboard.security.social.SocialSession;
import com.javaboard.security.social.SocialStart;
import com.javaboard.service.app.AppSignInCodeService;
import com.javaboard.service.member.MemberCardService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Where the member app opens its browser for an SNS sign-in or sign-up: {@code /app/social/<provider>?challenge=...}
 * marks the browser's session for the app ({@link AppHandoff}) and goes on to the provider like the web's SNS button.
 * With {@code again=true} (the app confirming who its member is) the provider asks for the sign-in again.
 * A site address (it uses the browser's session, like the pages that may follow), not part of {@code /api/v1}.
 */
@SitePage
public class AppSocialStartController {

    private final AppHandoff handoff;
    private final SocialProviders providers;
    private final AppSignInCodeService codes;
    private final MemberCardService cards;

    public AppSocialStartController(AppHandoff handoff, SocialProviders providers, AppSignInCodeService codes,
                                    MemberCardService cards) {
        this.handoff = handoff;
        this.providers = providers;
        this.codes = codes;
        this.cards = cards;
    }

    @GetMapping(AppHandoff.START + "{provider}")
    public String start(@PathVariable String provider, @RequestParam(required = false) String challenge,
                        @RequestParam(defaultValue = "false") boolean again, HttpServletRequest request) {
        if (providers.findByRegistrationId(provider) == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "사용할 수 없는 SNS입니다.");
        }
        if (!AppSignInCodeService.validChallenge(challenge)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "앱에서 다시 시작해 주세요.");
        }
        handoff.start(request, challenge);
        if (again) {
            SocialSession.requestAgain(request);
        }
        return "redirect:" + SocialStart.path(provider);
    }

    /**
     * Asks before linking an SNS account to the member the app's ticket names
     * ({@code POST /api/v1/me/social/<provider>/link}). The browser has no sign-in to compare with, so somebody sent
     * another member's address would otherwise link their own SNS account to that member without noticing.
     */
    @GetMapping(AppHandoff.START + "{provider}/link")
    public String confirmLink(@PathVariable String provider, @RequestParam(required = false) String ticket, Model model) {
        var enabled = enabled(provider);
        model.addAttribute("nickname", cards.card(codes.linkMember(ticket, enabled.id()), false).orElseThrow().nickname());
        model.addAttribute("providerId", enabled.id());
        model.addAttribute("providerLabel", enabled.label());
        model.addAttribute("ticket", ticket);
        return "social/app-link";
    }

    /** Links it as the web's link button does; ends at the app's address with {@code linked=true} or {@code error=<reason>}. */
    @PostMapping(AppHandoff.START + "{provider}/link")
    public String link(@PathVariable String provider, @RequestParam(required = false) String ticket,
                       HttpServletRequest request, Model model) {
        var enabled = enabled(provider);
        SocialSession.requestLink(request, codes.takeLink(ticket, enabled.id()), enabled.id());
        handoff.startLink(request);
        return SocialStart.page(model, enabled.id());
    }

    private SocialProvider enabled(String provider) {
        return providers.enabled().stream().filter(candidate -> candidate.id().equals(provider)).findFirst()
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "사용할 수 없는 SNS입니다."));
    }
}
