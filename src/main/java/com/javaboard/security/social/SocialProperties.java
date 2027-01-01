package com.javaboard.security.social;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

import java.util.Map;

/**
 * Credentials of the SNS sign-in providers ({@code javaboard.oauth.<provider>.*}, set through environment variables
 * such as {@code JAVABOARD_OAUTH_NAVER_CLIENT_ID}; see application.yml). A provider without them is not offered.
 * The endpoint settings are left empty in normal use (each provider knows its own) and exist so tests can point a
 * provider at a local fake server. Never log these values.
 */
@ConfigurationProperties("javaboard")
public record SocialProperties(Map<String, Provider> oauth) {

    public SocialProperties {
        oauth = oauth == null ? Map.of() : Map.copyOf(oauth);
    }

    /** The settings of one provider, or empty settings when none are given. */
    public Provider provider(String id) {
        return oauth.getOrDefault(id, Provider.EMPTY);
    }

    /**
     * @param clientId         the app's client id (Apple: the Services ID)
     * @param clientSecret     the client secret (not used by Apple, which signs one with its key)
     * @param teamId           Apple only: the developer team id
     * @param keyId            Apple only: the id of the Sign in with Apple key
     * @param privateKeyPath   Apple only: path of that key's .p8 file (PKCS#8 PEM)
     * @param adminKey         Kakao only: the app's admin key, which proves Kakao's disconnect notices and ends a
     *                         withdrawn member's connection
     */
    public record Provider(String clientId, String clientSecret, String teamId, String keyId, String privateKeyPath,
                           String authorizationUri, String tokenUri, String userInfoUri, String jwkSetUri,
                           String issuerUri, String adminKey, String unlinkUri) {

        static final Provider EMPTY = new Provider(null, null, null, null, null, null, null, null, null, null, null, null);

        /** Whether every one of the values is set (not blank). */
        public static boolean allSet(String... values) {
            for (var value : values) {
                if (!StringUtils.hasText(value)) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public String toString() {
            return "Provider[clientId=" + clientId + "]";
        }
    }
}
