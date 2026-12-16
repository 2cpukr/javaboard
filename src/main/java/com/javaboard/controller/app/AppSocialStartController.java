package com.javaboard.controller.app;

import com.javaboard.exception.BusinessException;
import com.javaboard.security.app.AppHandoff;
import com.javaboard.security.social.SocialSession;
import com.javaboard.security.social.SocialProviders;
import com.javaboard.security.social.SocialStart;
import com.javaboard.service.app.AppSignInCodeService;
import com.javaboard.controller.site.SitePage;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Where the member app opens its browser for an SNS sign-in or sign-up: {@code /app/social/<provider>?challenge=...}
 * marks the browser's session for the app ({@link AppHandoff}) and goes on to the provider like the web's SNS button.
 * A site address (it uses the browser's session, like the pages that may follow), not part of {@code /api/v1}.
 */
@SitePage
public class AppSocialStartController {

    private final AppHandoff handoff;
    private final SocialProviders providers;
    private final AppSignInCodeService codes;

    public AppSocialStartController(AppHandoff handoff, SocialProviders providers, AppSignInCodeService codes) {
        this.handoff = handoff;
        this.providers = providers;
        this.codes = codes;
    }

    @GetMapping(AppHandoff.START + "{provider}")
    public String start(@PathVariable String provider, @RequestParam(required = false) String challenge,
                        HttpServletRequest request) {
        if (providers.findByRegistrationId(provider) == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "사용할 수 없는 SNS입니다.");
        }
        if (!AppSignInCodeService.validChallenge(challenge)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "앱에서 다시 시작해 주세요.");
        }
        handoff.start(request, challenge);
        return "redirect:" + SocialStart.path(provider);
    }

    /**
     * Linking an SNS account to the member the app's ticket names ({@code POST /api/v1/me/social/<provider>/link}),
     * as the web's link button does; it ends at the app's address with {@code linked=true} or {@code error=<reason>}.
     */
    @GetMapping(AppHandoff.START + "{provider}/link")
    public String link(@PathVariable String provider, @RequestParam(required = false) String ticket,
                       HttpServletRequest request) {
        var enabled = providers.enabled().stream().filter(candidate -> candidate.id().equals(provider)).findFirst()
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "사용할 수 없는 SNS입니다."));
        SocialSession.requestLink(request, codes.takeLink(ticket, enabled.id()), enabled.id());
        handoff.startLink(request);
        return "redirect:" + SocialStart.path(enabled.id());
    }
}
