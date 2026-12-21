package com.javaboard.security.social;

import java.io.Serial;
import java.io.Serializable;

/**
 * Who signed in at an SNS provider, as far as this site needs it. {@code email} and {@code nickname} are what the
 * provider shared and may be {@code null}. Kept in the session between the provider's answer and the sign-up or link
 * page, so it is serializable (sessions are stored in the database).
 *
 * @param provider        the provider's registration id, e.g. {@code naver}
 * @param providerUserId  the provider's stable id of the user
 * @param emailVerified   the provider says it checked that the user owns {@code email} (Google, Apple and Kakao tell;
 *                        for Naver only its own {@code @naver.com} mailbox counts)
 */
public record SocialProfile(String provider, String providerUserId, String email, String nickname, boolean emailVerified)
        implements Serializable {

    @Serial
    private static final long serialVersionUID = 2L;

    /** A profile whose email the provider did not vouch for. */
    public SocialProfile(String provider, String providerUserId, String email, String nickname) {
        this(provider, providerUserId, email, nickname, false);
    }
}
