package com.javaboard.security.social.disconnect;

import com.javaboard.security.social.SocialProperties;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Optional;

/**
 * 카카오 연결 해제 웹훅: Kakao sends the app's own admin key ({@code Authorization: KakaoAK <key>}), which only Kakao and
 * the site know, with the person's {@code user_id}. It expects 200 within three seconds.
 */
@Component
class KakaoDisconnectNotice implements DisconnectNotice {

    private static final String SCHEME = "KakaoAK ";

    private final String adminKey;

    KakaoDisconnectNotice(SocialProperties properties) {
        this.adminKey = properties.provider(provider()).adminKey();
    }

    @Override
    public String provider() {
        return "kakao";
    }

    @Override
    public boolean configured() {
        return StringUtils.hasText(adminKey);
    }

    @Override
    public Optional<Ended> read(HttpServletRequest request) {
        var sent = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (sent == null || !MessageDigest.isEqual(sent.strip().getBytes(StandardCharsets.UTF_8),
                (SCHEME + adminKey.strip()).getBytes(StandardCharsets.UTF_8))) {
            return Optional.empty();
        }
        return Optional.ofNullable(request.getParameter("user_id")).filter(StringUtils::hasText).map(Ended::now);
    }

    @Override
    public HttpStatus received() {
        return HttpStatus.OK;
    }
}
