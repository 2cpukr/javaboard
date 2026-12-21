package com.javaboard.dto.member;

/**
 * The existing account an SNS sign-in matched by email, as the link page shows it.
 *
 * @param maskedUsername  the username with most of it hidden (e.g. {@code mem*****}); {@code null} when the SNS did not verify
 *                        the email, so the page tells nothing about the account
 * @param providerLabel   the provider's name, e.g. 네이버
 * @param hasPassword     false when the account has no password to confirm with (made through another SNS)
 * @param admin           administrators cannot link SNS accounts
 */
public record SocialLinkCandidate(String maskedUsername, String providerLabel, boolean hasPassword, boolean admin) {

    public boolean linkable() {
        return hasPassword && !admin;
    }
}
