package com.javaboard.controller.admin;

/**
 * The signed-in administrator's second sign-in steps, for the admin header's "OTP" and "GitHub" links (user decision
 * 2026-12-21): the one in use reads plainly, the other is struck through in gray, and with neither both are struck
 * through in red with "미설정".
 *
 * @param otp          an OTP app is set up
 * @param github       a GitHub account is linked
 * @param githubReady  GitHub sign-in is configured on this server; without it the GitHub link is still shown and
 *                     opens the guide to setting it up (user decision 2026-12-22)
 */
public record AdminSecondSteps(boolean otp, boolean github, boolean githubReady) {

    /** When it is not known (no session check ran): shown as before this split, OTP in use. */
    static AdminSecondSteps unknown() {
        return new AdminSecondSteps(true, false, true);
    }

    /** Neither step is set up: the header warns. */
    public boolean none() {
        return !otp && !github;
    }
}
