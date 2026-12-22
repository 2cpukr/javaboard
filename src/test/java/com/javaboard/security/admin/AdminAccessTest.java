package com.javaboard.security.admin;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The admin door settings and how the secret path is written into addresses. */
class AdminAccessTest {

    @Test
    void readsThePathAndTheAllowedAddresses() {
        var access = new AdminAccess("/my-hidden_door1", " 203.0.113.7 , 10.0.0.0/8 ");
        assertThat(access.prefix()).isEqualTo("/my-hidden_door1");
        assertThat(access.allows("203.0.113.7")).isTrue();
        assertThat(access.allows("10.20.30.40")).isTrue();
        assertThat(access.allows("::ffff:10.1.1.1")).isTrue();
        assertThat(access.allows("203.0.113.8")).isFalse();
        assertThat(access.allows("0:0:0:0:0:0:0:1")).isFalse();

        var open = new AdminAccess("", "");
        assertThat(open.prefix()).isEmpty();
        assertThat(open.allows("198.51.100.1")).isTrue();
    }

    @Test
    void wrongValuesStopTheServer() {
        for (var path : new String[]{"short", "admin", "has/slash", "has space in it", "한글경로입니다요"}) {
            assertThatThrownBy(() -> new AdminAccess(path, "")).as(path)
                    .isInstanceOf(IllegalStateException.class).hasMessage(AdminAccess.BAD_PATH);
        }
        assertThatThrownBy(() -> new AdminAccess("", "203.0.113.7, 300.1.1.1"))
                .isInstanceOf(IllegalStateException.class).hasMessage(AdminAccess.BAD_ADDRESS + "300.1.1.1");
    }

    @Test
    void writesTheSecretPathOnlyIntoAdminAddressesOfThisSite() {
        var access = new AdminAccess("door-1234", "");
        assertThat(secret(access, "/admin")).isEqualTo("/door-1234/admin");
        assertThat(secret(access, "/admin/dashboard?page=2#top")).isEqualTo("/door-1234/admin/dashboard?page=2#top");
        assertThat(secret(access, "/api/admin/settings")).isEqualTo("/door-1234/api/admin/settings");
        assertThat(secret(access, "http://example.com:8080/admin/login")).isEqualTo("http://example.com:8080/door-1234/admin/login");
        assertThat(secret(access, "/door-1234/admin/login")).isEqualTo("/door-1234/admin/login");
        for (var other : new String[]{"/administrator", "/board/admin", "/api/v1/boards", "../api/admin/settings",
                "//evil.example/admin", "https://other.example/admin/login", "/?next=/admin", "mailto:admin"}) {
            assertThat(secret(access, other)).as(other).isEqualTo(other);
        }
        assertThat(access.secret("/board/admin/login", "/board", "example.com")).isEqualTo("/board/door-1234/admin/login");
        assertThat(access.secret("/admin/login", "/board", "example.com")).isEqualTo("/admin/login");
        assertThat(secret(new AdminAccess("", ""), "/admin/login")).isEqualTo("/admin/login");
    }

    @Test
    void redirectsAndLocationHeadersCarryTheSecretPath() throws Exception {
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();
        var links = new AdminLinks(response, request, new AdminAccess("door-1234", ""), new AdminEntrances(java.util.List.of(), null));
        links.sendRedirect("/admin/login");
        assertThat(response.getRedirectedUrl()).isEqualTo("/door-1234/admin/login");
        links.setHeader("Location", "/api/admin/boards/3");
        assertThat(response.getHeader("Location")).isEqualTo("/door-1234/api/admin/boards/3");
    }

    private static String secret(AdminAccess access, String url) {
        return access.secret(url, "", "example.com");
    }
}
