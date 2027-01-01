package com.javaboard.security.social;

import org.springframework.ui.Model;

/**
 * Sending a member who posted a form on to an SNS sign-in ({@code /oauth2/authorization/<id>}): re-checking who they
 * are, or linking an account. A redirect cannot do it, because CSP {@code form-action 'self'} also covers where a
 * form's redirects end, so the browser would stop; the answer is a page of this site ({@code social/continue.html})
 * whose link a script follows at once.
 */
public final class SocialStart {

    /** The page that moves on to the provider. */
    public static final String VIEW = "social/continue";

    private SocialStart() {
    }

    /** Where the SNS sign-in for this registration id starts. */
    public static String path(String providerId) {
        return "/oauth2/authorization/" + providerId;
    }

    /** {@link #page} for connecting another SNS account through a mailed link ({@link SocialSession#requestConnect}). */
    public static String connectPage(Model model, String providerId) {
        model.addAttribute("socialStart", path(providerId) + "?" + SocialSession.CONNECT_PARAMETER + "=true");
        return VIEW;
    }

    /** Puts the sign-in address on the model and names the page that follows it. */
    public static String page(Model model, String providerId) {
        model.addAttribute("socialStart", path(providerId));
        return VIEW;
    }
}
