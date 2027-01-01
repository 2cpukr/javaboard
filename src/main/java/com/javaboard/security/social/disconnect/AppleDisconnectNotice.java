package com.javaboard.security.social.disconnect;

import com.javaboard.security.social.AppleProvider;
import com.javaboard.security.social.SocialCalls;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Apple's server-to-server notifications ("Processing changes for Sign in with Apple accounts"): JSON with a
 * {@code payload} signed by Apple's key. {@code consent-revoked} (the person stopped using Apple here) and
 * {@code account-deleted} (their Apple Account goes) end the connection; the other events, about mail forwarding,
 * change nothing here. Whose app it is for ({@code aud}) is not asked: Apple does not say whether that names the
 * Services ID the site knows or its primary App ID, and a person's id is another one for every developer team, so a
 * notice made for somebody else's app names nobody here.
 */
@Component
class AppleDisconnectNotice implements DisconnectNotice {

    private static final Set<String> ENDS = Set.of("consent-revoked", "account-deleted", "account-delete");
    private static final int LARGEST = 64 * 1024;
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final AppleProvider apple;
    private final SocialCalls calls;
    private volatile NimbusJwtDecoder decoder;

    AppleDisconnectNotice(AppleProvider apple, SocialCalls calls) {
        this.apple = apple;
        this.calls = calls;
    }

    @Override
    public String provider() {
        return "apple";
    }

    @Override
    public boolean configured() {
        return apple.registration().isPresent();
    }

    @Override
    public Optional<Ended> read(HttpServletRequest request) {
        try {
            var notice = decoder().decode(JSON.readTree(request.getInputStream().readNBytes(LARGEST)).path("payload").asString(""));
            return notice.getIssuedAt() == null ? Optional.empty() : Optional.of(ended(notice));
        } catch (JwtException | JacksonException | IOException e) {
            return Optional.empty();
        }
    }

    private static Ended ended(Jwt notice) {
        var event = event(notice.getClaims().get("events"));
        var user = event.path("sub").asString("");
        return ENDS.contains(event.path("type").asString("")) && !user.isBlank()
                ? new Ended(user, notice.getIssuedAt()) : Ended.NOTHING;
    }

    /** An object as Apple's guide shows it, or the same as text. */
    private static JsonNode event(Object events) {
        return events instanceof Map<?, ?> ? JSON.valueToTree(events) : JSON.readTree(events == null ? "{}" : events.toString());
    }

    @SuppressWarnings("removal")  // as in SocialCalls
    private NimbusJwtDecoder decoder() {
        var known = decoder;
        if (known == null) {
            var addresses = apple.registration().orElseThrow().getProviderDetails();
            known = NimbusJwtDecoder.withJwkSetUri(addresses.getJwkSetUri()).restOperations(calls.others()).build();
            known.setJwtValidator(new JwtIssuerValidator(addresses.getIssuerUri()));
            decoder = known;
        }
        return known;
    }

    @Override
    public HttpStatus received() {
        return HttpStatus.OK;
    }
}
