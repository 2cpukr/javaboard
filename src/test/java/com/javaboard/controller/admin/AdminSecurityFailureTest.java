package com.javaboard.controller.admin;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.dto.settings.SiteSettingUpdateRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Refused sign-ins and requests: problem answers, audit rows, CSRF and method security. */
class AdminSecurityFailureTest extends AdminWebTestSupport {

    @Test
    void regularUserIsForbidden() throws Exception {
        var problem = assertProblem(get(PATH, "test-member"), 403, "요청에 대한 접근이 거부되었습니다.");
        assertThat(problem.read("$.title", String.class)).isEqualTo("Forbidden");
        assertThat(get("/api/admin/not-mapped", "test-member").statusCode()).isEqualTo(403);
    }

    @Test
    void inactiveAdminHasNoAccessToAdminApi() throws Exception {
        assertProblem(get(PATH, "test-inactive-admin"), 403, "요청에 대한 접근이 거부되었습니다.");
        assertProblem(put("test-inactive-admin", PUT_BODY, true), 403, "요청에 대한 접근이 거부되었습니다.");
        assertThat(repository.findById(TEST_KEY).orElseThrow().getSettingValue()).isEmpty();
    }

    @Test
    void existingBrowserSessionLosesAdminAccessWhenAdminIsDeactivated() throws Exception {
        var cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            login(client, "test-session-admin");

            var settings = request(PATH, null).build();
            var page = request(PAGE, null).setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE).build();
            assertThat(client.send(settings, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(200);
            assertThat(client.send(page, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(200);

            var user = userRepository.findByUsername("test-session-admin").orElseThrow();
            var account = adminUserRepository.findByUser_Id(user.getId()).orElseThrow();
            account.setIsActive(false);
            adminUserRepository.save(account);

            assertProblem(client.send(settings, HttpResponse.BodyHandlers.ofString()), 403, "요청에 대한 접근이 거부되었습니다.");
            assertThat(client.send(page, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(403);
        }
    }

    @Test
    void nonActiveUserCannotAuthenticateEvenWithAnActiveAdminRecord() throws Exception {
        try (var client = browser()) {
            assertThat(adminLoginRedirect(client, "test-disabled-user", "test-password")).startsWith(ADMIN_LOGIN + "?error");
        }
        assertSecurityAudit("LOGIN_FAILURE", ADMIN_LOGIN, "ACCOUNT_DISABLED", "test-disabled-user");
        assertProblem(get(PATH, "test-disabled-user"), 401, "인증이 필요합니다.");
    }

    @Test
    void theAdminApiTakesNoPasswordOnTheRequest() throws Exception {
        // HTTP Basic has no OTP step: even an administrator's right password on the request is not a sign-in.
        String token = Base64.getEncoder().encodeToString(("test-admin:test-password").getBytes(StandardCharsets.UTF_8));
        for (var path : new String[]{PATH, "/admin/dashboard"}) {
            var response = send(request(path, null).header(HttpHeaders.AUTHORIZATION, "Basic " + token));
            assertThat(response.statusCode()).as(path).isIn(401, 302);
            assertThat(response.headers().firstValue(HttpHeaders.WWW_AUTHENTICATE)).as(path).isEmpty();
        }
    }

    @Test
    void failedFormLoginPreservesRedirectAndAuditsOnlySafeMetadata() throws Exception {
        var cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            var loginPage = client.send(htmlRequest("/admin/login").build(), HttpResponse.BodyHandlers.ofString());
            assertThat(loginPage.statusCode()).isEqualTo(200);
            String message = "아이디 또는 비밀번호가 올바르지 않습니다.";
            assertThat(loginPage.body()).doesNotContain(message);
            var response = submitLogin(client, "/admin/login?secret=private", loginPage.body(), "test-admin", "wrong-secret");
            assertThat(response.statusCode()).isEqualTo(302);
            var location = URI.create(response.headers().firstValue(HttpHeaders.LOCATION).orElseThrow());
            assertThat(location.getPath()).isEqualTo("/admin/login");
            assertThat(location.getQuery()).isEqualTo("error=true");
            var errorPage = client.send(htmlRequest(location.getPath() + "?" + location.getQuery()).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(errorPage.statusCode()).isEqualTo(200);
            assertThat(errorPage.body()).satisfies(inOrder("login-error", "role=\"alert\"", message, "<form"));
            assertSecurityAudit("LOGIN_FAILURE", "/admin/login", "BAD_CREDENTIALS", "test-admin");
        }
    }

    @Test
    void deniedApiAndUiRequestsAreAudited() throws Exception {
        assertProblem(get(PATH, null), 401, "인증이 필요합니다.");
        assertSecurityAudit("ACCESS_DENIED", PATH, "AUTHENTICATION_REQUIRED");

        assertProblem(get(PATH, "test-member"), 403, "요청에 대한 접근이 거부되었습니다.");
        assertSecurityAudit("ACCESS_DENIED", PATH, "INSUFFICIENT_PRIVILEGE");

        assertProblem(put("test-admin", PUT_BODY, false), 403, "요청에 대한 접근이 거부되었습니다.");
        assertSecurityAudit("ACCESS_DENIED", PATH, "CSRF_REJECTED");

        assertThat(send(request(PAGE, null).setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE)).statusCode())
                .isEqualTo(302);
        assertSecurityAudit("ACCESS_DENIED", PAGE, "AUTHENTICATION_REQUIRED");

        assertThat(get(PAGE, null).statusCode()).isEqualTo(401);
        assertSecurityAudit("ACCESS_DENIED", PAGE, "AUTHENTICATION_REQUIRED");

        assertThat(get(PAGE, "test-member").statusCode()).isEqualTo(403);
        assertSecurityAudit("ACCESS_DENIED", PAGE, "INSUFFICIENT_PRIVILEGE");
    }

    @Test
    void failureAuditCommitsEvenWhenTheCallingTransactionRollsBack() {
        String key = "site.security-audit-rollback";
        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            repository.save(new SiteSetting(key, "rollback", "STRING", null));
            auditRecorder.recordSecurityFailure(AuditAction.ACCESS_DENIED, PATH, "INSUFFICIENT_PRIVILEGE",
                    "127.0.0.1", "Javaboard-Integration-Test");
            throw new IllegalStateException("rollback");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(repository.existsById(key)).isFalse();
        assertSecurityAudit("ACCESS_DENIED", PATH, "INSUFFICIENT_PRIVILEGE");
    }

    @Test
    void controllerMethodsRequireAdminIndependentlyOfUrlSecurity() {
        var member = org.springframework.security.core.userdetails.User.withUsername("test-member")
                .password("unused").roles("USER").build();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(member, null, member.getAuthorities()));
        SecurityContextHolder.setContext(context);
        try {
            assertThatThrownBy(controller::findAll).isInstanceOf(AccessDeniedException.class);
            var request = new SiteSettingUpdateRequest(TEST_KEY, "");
            assertThatThrownBy(() -> controller.updateSetting(request)).isInstanceOf(AccessDeniedException.class);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void unauthenticatedRequestIsRejected() throws Exception {
        var response = send(request(PATH, null).setHeader("Accept", MediaType.TEXT_HTML_VALUE));
        var problem = assertProblem(response, 401, "인증이 필요합니다.");
        assertThat(problem.read("$.title", String.class)).isEqualTo("Unauthorized");
        assertThat(response.headers().firstValue(HttpHeaders.WWW_AUTHENTICATE)).as("no password box").isEmpty();
    }

    @Test
    void unknownAccountsStayAnonymous() throws Exception {
        var response = get(PATH, "unknown-user");

        assertProblem(response, 401, "인증이 필요합니다.");
        assertThat(response.headers().firstValue(HttpHeaders.WWW_AUTHENTICATE)).isEmpty();
        assertThat(response.body()).doesNotContain("unknown-user");
    }

    @Test
    void nonApiPathStillRedirectsToFormLogin() throws Exception {
        var response = send(request("/my/profile", null).setHeader("Accept", MediaType.TEXT_HTML_VALUE));

        assertThat(response.statusCode()).isEqualTo(302);
        assertThat(response.headers().firstValue(HttpHeaders.LOCATION)).hasValueSatisfying(value ->
                assertThat(value).contains("/login"));
    }

    @Test
    void regularUserCannotPutEvenWithCsrfToken() throws Exception {
        assertProblem(put("test-member", PUT_BODY, true), 403, "요청에 대한 접근이 거부되었습니다.");
        assertThat(repository.findById(TEST_KEY).orElseThrow().getSettingValue()).isEmpty();
    }

    @Test
    void unauthenticatedPutWithCsrfTokenIsRejected() throws Exception {
        assertProblem(put(null, PUT_BODY, true), 401, "인증이 필요합니다.");
    }

    @Test
    void adminCannotPutWithoutCsrfToken() throws Exception {
        assertProblem(put("test-admin", PUT_BODY, false), 403, "요청에 대한 접근이 거부되었습니다.");
    }
}
