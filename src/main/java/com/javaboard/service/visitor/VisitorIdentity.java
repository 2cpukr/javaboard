package com.javaboard.service.visitor;

import com.javaboard.domain.common.Sha256;
import com.javaboard.security.DatabaseUserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;

import java.util.Optional;

/**
 * Who is requesting a site page, for counting people (current visitors, daily visitors): a member by their user id
 * however many browsers they use, a guest by IP address and browser (or the member app and its platform). {@code key} is a SHA-256 hash (64 hex
 * characters), so neither the IP address nor the member id is stored with it; members and guests never collide.
 *
 * @param userId the signed-in account, or {@code null} for a guest
 */
public record VisitorIdentity(String key, Long userId) {

    /** The visitor of this request; empty for robots (and requests without a User-Agent), which are not counted. */
    public static Optional<VisitorIdentity> of(HttpServletRequest request, Authentication authentication) {
        var userAgent = request.getHeader(HttpHeaders.USER_AGENT);
        if (VisitorAgent.isRobot(userAgent)) {
            return Optional.empty();
        }
        var principal = authentication != null ? authentication.getPrincipal() : null;
        if (principal instanceof DatabaseUserPrincipal member) {
            return Optional.of(new VisitorIdentity(Sha256.hex("member:" + member.getUserId()), member.getUserId()));
        }
        return Optional.of(new VisitorIdentity(guestKey(request), null));
    }

    /** The app's User-Agent is the same on every phone, so its platform is told apart too. */
    public static String guestKey(HttpServletRequest request) {
        var platform = AppPlatform.of(request).map(app -> "|" + app.id()).orElse("");
        return Sha256.hex("guest:" + request.getRemoteAddr() + "|" + request.getHeader(HttpHeaders.USER_AGENT) + platform);
    }

    public boolean member() {
        return userId != null;
    }
}
