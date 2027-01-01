package com.javaboard.security.social.disconnect;

/**
 * Ends a person's connection with the site at one SNS, as the site asks for it when a member withdraws
 * ({@link SocialUnlinks}). Add an SNS by adding a {@code @Component} that implements this.
 */
interface SocialUnlink {

    /** The provider id, as in {@code user_oauth_accounts.provider}. */
    String provider();

    /** Whether the SNS can be asked about this link: the site's keys are set, and it has the token the SNS wants. */
    boolean possible(String revokeToken);

    /** Returns once the connection is over (or was already); throws when the SNS could not be reached or refused. */
    void unlink(String providerUserId, String revokeToken);
}
