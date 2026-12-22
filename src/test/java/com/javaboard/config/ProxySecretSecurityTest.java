package com.javaboard.config;

import com.javaboard.repository.audit.SecurityAuditLogRepository;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.net.http.HttpRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Security: only the site's own nginx, which knows the secret, says where a visitor comes from. */
@ActiveProfiles("prod")
@TestPropertySource(properties = {"javaboard.security.proxy-secret=" + ProxySecretSecurityTest.SECRET,
        "javaboard.security.admin.allowed-ips=203.0.113.7"})
class ProxySecretSecurityTest extends WebIntegrationTest {

    static final String SECRET = "test-proxy-secret-test-proxy-secret";

    @Autowired private SecurityAuditLogRepository audits;
    @Value("${server.address}") private String address;

    @Test
    void aMadeUpVisitorAddressCountsOnlyWithTheProxysSecret() throws Exception {
        assertThat(adminLogin(null)).as("someone else on the server").isEqualTo(404);
        assertThat(adminLogin("test-proxy-secret-test-proxy-secreT")).isEqualTo(404);
        assertThat(adminLogin(SECRET)).isEqualTo(200);
    }

    @Test
    void withoutTheSecretTheRealAddressIsRecorded() throws Exception {
        send(forwarded("/api/v1/me", "198.51.100.9"));
        assertThat(lastAddress()).isEqualTo("127.0.0.1");
        send(forwarded("/api/v1/me", "198.51.100.9").header(ProxySecret.HEADER, SECRET));
        assertThat(lastAddress()).isEqualTo("198.51.100.9");
        assertThat(send(forwarded("/login", "198.51.100.9")).headers().firstValue("Strict-Transport-Security")).isEmpty();
    }

    @Test
    void productionListensOnlyToThisServerUnlessTold() {
        assertThat(address).isEqualTo("127.0.0.1");
    }

    @Test
    void aShortSecretIsRefusedAtStartupWithoutShowingIt() {
        assertThatThrownBy(() -> new ProxySecret("short-one")).hasMessageContaining("JAVABOARD_PROXY_SECRET")
                .hasMessageNotContaining("short-one");
    }

    private int adminLogin(String secret) throws Exception {
        var request = forwarded("/admin/login", "203.0.113.7");
        if (secret != null) {
            request.header(ProxySecret.HEADER, secret);
        }
        return send(request).statusCode();
    }

    private HttpRequest.Builder forwarded(String path, String visitor) {
        return htmlRequest(path).header("X-Forwarded-For", visitor).header("X-Forwarded-Proto", "https");
    }

    private String lastAddress() {
        return audits.findAll(Sort.by(Sort.Direction.DESC, "id")).getFirst().getIpAddress();
    }
}
