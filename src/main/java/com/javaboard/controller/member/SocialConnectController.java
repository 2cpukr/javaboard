package com.javaboard.controller.member;

import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.member.SocialMemberView;
import com.javaboard.security.social.SocialProviders;
import com.javaboard.security.social.SocialSession;
import com.javaboard.security.social.SocialStart;
import com.javaboard.service.member.connect.SocialConnectMails;
import com.javaboard.service.member.connect.SocialConnectService;
import com.javaboard.service.settings.DisplayTime;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Optional;

/**
 * "새 SNS 연결" ({@code templates/connect-sns.html}), the mailed link of {@link SocialConnectMails}: whose account it is and a
 * button for each SNS. The button sends the member to the SNS, which asks them to sign in there
 * ({@link SocialSession#asksAgain}); the answer comes back to {@code SocialLoginHandler}, which connects it and signs them
 * in, or brings them back here with {@code ?error=}: the session then knows the link, whose token is not repeated in an address.
 */
@SitePage
public class SocialConnectController {

    private static final String VIEW = "connect-sns";

    private final SocialConnectService connects;
    private final SocialProviders providers;
    private final DisplayTime displayTime;

    public SocialConnectController(SocialConnectService connects, SocialProviders providers, DisplayTime displayTime) {
        this.connects = connects;
        this.providers = providers;
        this.displayTime = displayTime;
    }

    @GetMapping(SocialConnectMails.PATH)
    public String page(@RequestParam(required = false) String token, HttpServletRequest request, HttpServletResponse response,
                       Model model) {
        return show(find(token, request), token, response, model);
    }

    @PostMapping(SocialConnectMails.PATH)
    public String start(@RequestParam(required = false) String token, @RequestParam(defaultValue = "") String provider,
                        HttpServletRequest request, HttpServletResponse response, Model model) {
        var opened = find(token, request);
        var chosen = providers.enabled().stream().filter(candidate -> candidate.id().equals(provider)).findFirst();
        if (opened.isEmpty() || chosen.isEmpty()) {
            return show(opened, token, response, model);
        }
        response.setHeader("Referrer-Policy", "no-referrer");
        SocialSession.requestConnect(request, opened.get().mailId(), chosen.get().id());
        return SocialStart.connectPage(model, chosen.get().id());
    }

    private Optional<SocialConnectService.Opened> find(String token, HttpServletRequest request) {
        return token != null && !token.isBlank() ? connects.open(token) : SocialSession.connecting(request).flatMap(connects::open);
    }

    /** The token is kept out of the referrer of anything the page loads. */
    private String show(Optional<SocialConnectService.Opened> opened, String token, HttpServletResponse response, Model model) {
        response.setHeader("Referrer-Policy", "no-referrer");
        opened.ifPresent(found -> {
            model.addAttribute("member", new SocialMemberView(found.nickname(), displayTime.formatDate(found.joinedAt())));
            model.addAttribute("token", token);
            model.addAttribute("providers", providers.enabled());
        });
        return VIEW;
    }
}
