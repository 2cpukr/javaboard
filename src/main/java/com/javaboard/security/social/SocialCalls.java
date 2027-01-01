package com.javaboard.security.social;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.converter.FormHttpMessageConverter;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.oauth2.client.endpoint.RestClientAuthorizationCodeTokenResponseClient;
import org.springframework.security.oauth2.client.http.OAuth2ErrorResponseErrorHandler;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestTemplate;

import java.net.http.HttpClient;
import java.time.Duration;

/**
 * The calls an SNS sign-in waits for, to the provider's token and user info addresses. Spring Security's own wait for
 * the answer without end, so a provider that hangs would hold the site's requests; here a call that takes longer than
 * {@code javaboard.social.timeout} (10 seconds) fails, and the member is back on the login page with an error like any
 * failed SNS sign-in. (The keys that sign ID tokens are read by Spring Security with its own limit, 30 seconds.)
 */
@Component
public class SocialCalls {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);

    private final RestClientAuthorizationCodeTokenResponseClient tokens = new RestClientAuthorizationCodeTokenResponseClient();
    private final DefaultOAuth2UserService users = new DefaultOAuth2UserService();
    private final OidcUserService oidcUsers = new OidcUserService();
    @SuppressWarnings("removal")  // NimbusJwtDecoder takes nothing but RestOperations yet
    private final RestTemplate others;

    @SuppressWarnings("removal")  // DefaultOAuth2UserService takes nothing but RestOperations yet
    public SocialCalls(@Value("${javaboard.social.timeout:10s}") Duration timeout) {
        var requests = requests(timeout);
        var errors = new OAuth2ErrorResponseErrorHandler();
        // Apart from the limits, what Spring Security sets up for these calls itself.
        tokens.setRestClient(RestClient.builder().requestFactory(requests)
                .configureMessageConverters(converters -> {
                    converters.addCustomConverter(new FormHttpMessageConverter());
                    converters.addCustomConverter(new OAuth2AccessTokenResponseHttpMessageConverter());
                })
                .defaultStatusHandler(HttpStatusCode::isError, (request, response) ->
                        errors.handleError(request.getURI(), request.getMethod(), response))
                .build());
        var userInfo = new RestTemplate(requests);
        userInfo.setErrorHandler(errors);
        users.setRestOperations(userInfo);
        oidcUsers.setOauth2UserService(users);
        others = new RestTemplate(requests);
    }

    private static ClientHttpRequestFactory requests(Duration timeout) {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
        factory.setReadTimeout(timeout);
        return factory;
    }

    /** Every other call to an SNS: ending a connection, Apple's keys for its notices. An answer of 400 and up throws. */
    @SuppressWarnings("removal")
    public RestTemplate others() {
        return others;
    }

    /** Trades the code the browser brought back for the access token (and the ID token). */
    public OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> tokens() {
        return tokens;
    }

    /** Who signed in, asked with the access token. */
    public OAuth2UserService<OAuth2UserRequest, OAuth2User> users() {
        return users;
    }

    /** Who signed in at an OpenID Connect provider: the ID token, and its user info address when it has one. */
    public OAuth2UserService<OidcUserRequest, OidcUser> oidcUsers() {
        return oidcUsers;
    }
}
