package com.javaboard.controller.member;

import com.javaboard.security.ReauthTarget;
import com.javaboard.service.member.SocialAccountQueryService;
import com.javaboard.service.member.reauth.ReauthService;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

/**
 * The page that asks an account without a password who it is once more ({@code templates/my/confirm.html}): signing in again
 * with a linked SNS account or typing a mailed code ({@link MyReauthController}). It stands in front of what the member
 * was about to change ({@link ReauthTarget}) and leads back to it. An account with a password types it with the change.
 */
@Component
public class MyReauthPage {

    private static final String VIEW = "my/confirm";

    private final ReauthService reauth;
    private final SocialAccountQueryService socialAccounts;

    public MyReauthPage(ReauthService reauth, SocialAccountQueryService socialAccounts) {
        this.reauth = reauth;
        this.socialAccounts = socialAccounts;
    }

    String ask(Long userId, ReauthTarget target, Model model) {
        model.addAttribute("target", target);
        model.addAttribute("reauth", reauth.options(userId));
        model.addAttribute("socialLinks", socialAccounts.links(userId));
        return VIEW;
    }
}
