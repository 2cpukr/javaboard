package com.javaboard.controller.member;

import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.ReauthSession;
import com.javaboard.security.ReauthTarget;
import com.javaboard.service.member.MemberSelfService;
import com.javaboard.service.member.SocialAccountQueryService;
import com.javaboard.service.member.reauth.ReauthService;
import com.javaboard.service.settings.DisplayTime;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

/**
 * The confirmation that stands in front of the member's account pages ({@link ReauthTarget}): until the member
 * confirms who they are in this session ({@link ReauthSession}), those pages show {@code templates/my/confirm.html}
 * instead — the password, or for an account without one a linked SNS sign-in or a mailed code
 * ({@link MyReauthController}).
 */
@Component
public class MyReauthPage {

    static final String VIEW = "my/confirm";

    private final MemberSelfService members;
    private final ReauthService reauth;
    private final SocialAccountQueryService socialAccounts;
    private final DisplayTime displayTime;

    public MyReauthPage(MemberSelfService members, ReauthService reauth, SocialAccountQueryService socialAccounts,
                        DisplayTime displayTime) {
        this.members = members;
        this.reauth = reauth;
        this.socialAccounts = socialAccounts;
        this.displayTime = displayTime;
    }

    /** Whether the member confirmed in this session; if not, fills the model for {@link #VIEW}. */
    boolean passed(DatabaseUserPrincipal principal, HttpServletRequest request, Model model, ReauthTarget target) {
        var until = ReauthSession.until(request, principal.getUserId());
        if (until.isPresent()) {
            model.addAttribute("reauthUntil", displayTime.format(until.get()));
            return true;
        }
        var profile = members.profile(principal.getUserId());
        model.addAttribute("profile", profile);
        model.addAttribute("target", target);
        if (!profile.hasPassword()) {
            model.addAttribute("reauth", reauth.options(principal.getUserId()));
            model.addAttribute("socialLinks", socialAccounts.links(principal.getUserId()));
        }
        return false;
    }
}
