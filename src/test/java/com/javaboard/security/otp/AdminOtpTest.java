package com.javaboard.security.otp;

import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.security.LoginAttemptLimiter;
import com.javaboard.support.WebIntegrationTest;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Administrator OTP: setting it up on the own page, the OTP step at sign-in (codes once, wrong codes; no recovery codes),
 * the site setting that requires it, HTTP Basic refused, turning off and a super administrator's reset. Usernames start
 * with "otp-" (contexts are shared); the setting is switched off again after each test.
 */
class AdminOtpTest extends WebIntegrationTest {

    private static final String PASSWORD = "Otp!pass12";
    private static final Pattern SECRET = Pattern.compile("class=\"otp-secret[^\"]*\"[^>]*>([A-Z2-7 ]+)<");

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private LoginAttemptLimiter limiter;

    @Autowired
    private TotpCodes totp;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @AfterEach
    void switchOff() {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = 'false' WHERE setting_key = ?", OtpPolicy.ADMIN_REQUIRED_KEY);
        limiter.clear();
    }

    private AdminUser saveAdmin(String username, AdminRole role) {
        var user = userRepository.save(new User(username, passwordEncoder.encode(PASSWORD)));
        return grantAllAdminMenus(adminUserRepository.save(new AdminUser(user, role)));
    }

    private String code(String secret, int stepsAhead) {
        return totp.code(secret, TotpCodes.step(Instant.now()) + stepsAhead);
    }

    /** Lets the next code of the current time be accepted again (each code is accepted once). */
    private void forgetLastCode(String username) {
        jdbcTemplate.update("UPDATE users SET totp_last_step = NULL WHERE username = ?", username);
    }

    private boolean otpEnabled(String username) {
        return userRepository.findByUsername(username).orElseThrow().getTotpEnabled();
    }

    /** Sets OTP up on {@code page} (the own page or the sign-in setup page) and returns the secret. */
    private Enrolled enroll(HttpClient browser, String page) throws Exception {
        var shown = get(browser, page);
        var secret = SECRET.matcher(shown.body());
        assertThat(secret.find()).as(shown.body()).isTrue();
        var plain = secret.group(1).replace(" ", "");
        var saved = submitForm(browser, page, page.equals("/admin/otp") ? page : "/admin/login/otp-setup",
                Map.of("code", code(plain, 0)));
        // No recovery codes: the own page shows OTP on, the sign-in goes on to the dashboard.
        assertThat(location(saved)).isEqualTo(page.equals("/admin/otp") ? "/admin/otp" : "/admin/dashboard");
        assertThat(get(browser, "/admin/otp/codes").statusCode()).isEqualTo(404);
        return new Enrolled(plain);
    }

    private record Enrolled(String secret) {
    }

    private HttpResponse<String> sessionJson(HttpClient browser, String method, String path, String body) throws Exception {
        var request = request(path).header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .header("X-XSRF-TOKEN", xsrfToken(browser))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        return browser.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> requireOtp(HttpClient browser, boolean on) throws Exception {
        return sessionJson(browser, "PUT", "/api/admin/settings", """
                {"settingKey":"%s","settingValue":"%s","valueType":"BOOLEAN"}""".formatted(OtpPolicy.ADMIN_REQUIRED_KEY, on));
    }

    @Test
    void anAdministratorSetsOtpUpAndThenSignsInWithACodeOnce() throws Exception {
        saveAdmin("otp-admin", AdminRole.ADMIN);
        var first = browser();
        login(first, "otp-admin", PASSWORD);
        // Without OTP the header's link is struck through and says so.
        assertThat(get(first, "/admin/dashboard").body()).contains("href=\"/admin/otp#otp-app\"", "otp-off",
                "class=\"text-red-600 line-through\">OTP</span>", ">미설정</span>");
        // GitHub shows too although this server has no GitHub app, and says whom to ask (user decision 2026-12-22).
        assertThat(get(first, "/admin/dashboard").body()).contains("href=\"/admin/otp#github-account\"",
                "class=\"text-red-600 line-through\">GitHub</span>");
        assertThat(get(first, "/admin/otp").body()).contains("아직 쓸 수 없습니다.", "최고 관리자에게 설정을 부탁하세요")
                .doesNotContain("id=\"github-setup\"");
        var enrolled = enroll(first, "/admin/otp");
        assertThat(otpEnabled("otp-admin")).isTrue();
        assertThat(get(first, "/admin/dashboard").body()).contains("title=\"2단계 인증: OTP 사용 중\">OTP</a>")
                .doesNotContain("otp-off", ">미설정</span>");
        assertThat(lastAudit("ADMIN_OTP_ENABLE").get("DETAIL").toString()).startsWith("username=otp-admin");
        var stored = userRepository.findByUsername("otp-admin").orElseThrow().getTotpSecretEnc();
        assertThat(stored).startsWith("v1:").doesNotContain(enrolled.secret());
        assertThat(get(first, "/admin/otp").body()).contains("사용 중", "2단계 인증 초기화</strong>를 부탁하세요")
                .doesNotContain("복구 코드");

        // The password alone no longer signs in: the browser stays a visitor until the code.
        var second = browser();
        get(second, ADMIN_LOGIN + "?next=/admin/members");
        assertThat(adminLoginRedirect(second, "otp-admin", PASSWORD)).isEqualTo("/admin/login/otp");
        assertThat(location(get(second, "/admin/dashboard"))).isEqualTo(ADMIN_LOGIN);
        var wrong = submitForm(second, "/admin/login/otp", "/admin/login/otp", Map.of("code", "000000"));
        assertThat(wrong.statusCode()).isEqualTo(200);
        assertThat(wrong.body()).contains(OtpAccounts.WRONG_CODE);
        assertThat(lastAudit("LOGIN_FAILURE")).containsEntry("PATH", "/admin/login/otp").containsEntry("DETAIL", "OTP_INVALID");
        var next = code(enrolled.secret(), 1);
        assertThat(location(submitForm(second, "/admin/login/otp", "/admin/login/otp", Map.of("code", next))))
                .isEqualTo("/admin/members");
        assertThat(get(second, "/admin/dashboard").statusCode()).isEqualTo(200);
        assertThat(lastAudit("ADMIN_LOGIN_SUCCESS")).containsEntry("DETAIL", "otp=code");

        // The same code is not accepted twice, and nothing but a six-digit code is (no recovery codes).
        var third = browser();
        assertThat(adminLoginRedirect(third, "otp-admin", PASSWORD)).isEqualTo("/admin/login/otp");
        var shown = get(third, "/admin/login/otp").body();
        assertThat(shown).contains("OTP 코드").doesNotContain("복구 코드");
        assertThat(submitForm(third, "/admin/login/otp", "/admin/login/otp", Map.of("code", next)).body())
                .contains(OtpAccounts.WRONG_CODE);
        assertThat(submitForm(third, "/admin/login/otp", "/admin/login/otp", Map.of("code", "ABCDE-FGH23")).body())
                .contains(OtpAccounts.WRONG_CODE);

        // A secret saved under another key never matches (the key was replaced): refused, not an error page.
        var saved = jdbcTemplate.queryForObject("SELECT totp_secret_enc FROM users WHERE username = 'otp-admin'", String.class);
        jdbcTemplate.update("UPDATE users SET totp_secret_enc = 'v1:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA', totp_last_step = NULL"
                + " WHERE username = 'otp-admin'");
        var fifth = browser();
        assertThat(adminLoginRedirect(fifth, "otp-admin", PASSWORD)).isEqualTo("/admin/login/otp");
        var undecryptable = submitForm(fifth, "/admin/login/otp", "/admin/login/otp", Map.of("code", code(enrolled.secret(), 0)));
        assertThat(undecryptable.statusCode()).isEqualTo(200);
        assertThat(undecryptable.body()).contains(OtpAccounts.WRONG_CODE);
        jdbcTemplate.update("UPDATE users SET totp_secret_enc = ? WHERE username = 'otp-admin'", saved);

        // Without the code the password reaches only the member side (an ADMIN account is a member too), which the
        // admin API refuses.
        assertThat(send(request("/api/admin/users", "otp-admin", PASSWORD).GET()).statusCode()).isEqualTo(403);
    }

    @Test
    void wrongCodesCountAsFailedSignInsAndFiveEndTheWait() throws Exception {
        saveAdmin("otp-guess", AdminRole.ADMIN);
        var owner = browser();
        login(owner, "otp-guess", PASSWORD);
        enroll(owner, "/admin/otp");

        var guesser = browser();
        assertThat(adminLoginRedirect(guesser, "otp-guess", PASSWORD)).isEqualTo("/admin/login/otp");
        for (int i = 1; i < OtpSignInAttempts.MAX_FAILURES; i++) {
            assertThat(submitForm(guesser, "/admin/login/otp", "/admin/login/otp", Map.of("code", "000000")).statusCode())
                    .isEqualTo(200);
        }
        assertThat(location(submitForm(guesser, "/admin/login/otp", "/admin/login/otp", Map.of("code", "000000"))))
                .isEqualTo("/admin/login?error=true");
        assertThat(location(get(guesser, "/admin/login/otp"))).isEqualTo(ADMIN_LOGIN);
        assertThat(userRepository.findByUsername("otp-guess").orElseThrow().getFailedLoginCount())
                .isEqualTo(OtpSignInAttempts.MAX_FAILURES);
    }

    /** The password typed between wrong codes, on either side of the account, must not make room for more guesses. */
    @Test
    void onlyThePassedSecondStepClearsTheFailedSignIns() throws Exception {
        var account = saveAdmin("otp-again", AdminRole.ADMIN).getUser();
        transactionTemplate.executeWithoutResult(status -> entityManager.persist(
                new UserProfile(entityManager.find(User.class, account.getId()), "다시찍기")));
        var owner = browser();
        login(owner, "otp-again", PASSWORD);
        var enrolled = enroll(owner, "/admin/otp");

        var guesser = browser();
        for (int round = 1; round <= 3; round++) {
            assertThat(adminLoginRedirect(guesser, "otp-again", PASSWORD)).isEqualTo("/admin/login/otp");
            assertThat(submitForm(guesser, "/admin/login/otp", "/admin/login/otp", Map.of("code", "000000")).statusCode())
                    .isEqualTo(200);
            assertThat(failures("otp-again")).isEqualTo(round);
        }
        // The same account's member side: signing in there and confirming the password there.
        var member = browser();
        loginMember(member, "otp-again", PASSWORD);
        assertThat(failures("otp-again")).as("signed in as a member").isEqualTo(3);
        confirmIdentity(member, PASSWORD);
        assertThat(failures("otp-again")).as("confirmed the password as a member").isEqualTo(3);

        forgetLastCode("otp-again");
        assertThat(adminLoginRedirect(guesser, "otp-again", PASSWORD)).isEqualTo("/admin/login/otp");
        assertThat(location(submitForm(guesser, "/admin/login/otp", "/admin/login/otp",
                Map.of("code", code(enrolled.secret(), 0))))).isEqualTo("/admin/dashboard");
        assertThat(failures("otp-again")).as("signed in with the code").isZero();
    }

    private int failures(String username) {
        return userRepository.findByUsername(username).orElseThrow().getFailedLoginCount();
    }

    @Test
    void requiringOtpNeedsOwnOtpFirstAndSendsTheOthersToSetItUpAtSignIn() throws Exception {
        saveAdmin("otp-super", AdminRole.SUPER_ADMIN);
        saveAdmin("otp-plain", AdminRole.ADMIN);
        var superAdmin = browser();
        login(superAdmin, "otp-super", PASSWORD);
        get(superAdmin, "/admin/dashboard");
        assertProblem(requireOtp(superAdmin, true), 400, "/api/admin/settings", OtpPolicy.ENROLL_FIRST);
        enroll(superAdmin, "/admin/otp");
        assertThat(requireOtp(superAdmin, true).statusCode()).isEqualTo(200);
        // While required nobody turns their own off.
        assertThat(get(superAdmin, "/admin/otp").body()).doesNotContain("id=\"otp-disable\"");

        var plain = browser();
        assertThat(adminLoginRedirect(plain, "otp-plain", PASSWORD)).isEqualTo("/admin/login/otp");
        assertThat(location(get(plain, "/admin/login/otp"))).isEqualTo("/admin/login/otp-setup");
        assertThat(location(get(plain, "/admin/dashboard"))).isEqualTo(ADMIN_LOGIN);
        assertThat(submitForm(plain, "/admin/login/otp-setup", "/admin/login/otp-setup", Map.of("code", "000000")).body())
                .contains(OtpAccounts.WRONG_CODE, "otp-secret");
        enroll(plain, "/admin/login/otp-setup");
        assertThat(get(plain, "/admin/dashboard").statusCode()).isEqualTo(200);
        assertThat(otpEnabled("otp-plain")).isTrue();
        assertThat(lastAudit("ADMIN_LOGIN_SUCCESS")).containsEntry("DETAIL", "otp=setup");
        assertThat(lastAudit("ADMIN_OTP_ENABLE").get("DETAIL").toString()).startsWith("username=otp-plain");
    }

    @Test
    void anAdministratorExemptFromOtpSignsInWithoutItWhileOtpIsRequired() throws Exception {
        var exempt = saveAdmin("otp-exempt", AdminRole.ADMIN);
        exempt.setOtpExempt(true);
        adminUserRepository.save(exempt);
        saveAdmin("otp-not-exempt", AdminRole.ADMIN);
        jdbcTemplate.update("UPDATE site_settings SET setting_value = 'true' WHERE setting_key = ?", OtpPolicy.ADMIN_REQUIRED_KEY);

        assertThat(adminLoginRedirect(browser(), "otp-exempt", PASSWORD)).isEqualTo("/admin/dashboard");
        assertThat(adminLoginRedirect(browser(), "otp-not-exempt", PASSWORD)).isEqualTo("/admin/login/otp");
    }

    @Test
    void anAdministratorTurnsTheirOwnOtpOffWithACurrentCode() throws Exception {
        saveAdmin("otp-off", AdminRole.ADMIN);
        var browser = browser();
        login(browser, "otp-off", PASSWORD);
        var enrolled = enroll(browser, "/admin/otp");

        assertThat(submitForm(browser, "/admin/otp", "/admin/otp/disable", Map.of("code", "000000")).body())
                .contains(OtpAccounts.WRONG_CODE);
        assertThat(otpEnabled("otp-off")).isTrue();
        forgetLastCode("otp-off");
        assertThat(location(submitForm(browser, "/admin/otp", "/admin/otp/disable",
                Map.of("code", code(enrolled.secret(), 0))))).isEqualTo("/admin/otp");
        assertThat(otpEnabled("otp-off")).isFalse();
        assertThat(lastAudit("ADMIN_OTP_DISABLE").get("DETAIL").toString()).startsWith("username=otp-off");
        login(browser(), "otp-off", PASSWORD);
    }

    @Test
    void aSuperAdministratorResetsAnotherAdministratorsOtp() throws Exception {
        var lost = saveAdmin("otp-lost", AdminRole.ADMIN);
        saveAdmin("otp-boss", AdminRole.SUPER_ADMIN);
        saveAdmin("otp-peer", AdminRole.ADMIN);
        var owner = browser();
        login(owner, "otp-lost", PASSWORD);
        enroll(owner, "/admin/otp");

        var peer = browser();
        login(peer, "otp-peer", PASSWORD);
        get(peer, "/admin/dashboard");
        assertThat(sessionJson(peer, "DELETE", "/api/admin/users/" + lost.getId() + "/otp", null).statusCode()).isEqualTo(403);

        var boss = browser();
        login(boss, "otp-boss", PASSWORD);
        assertThat(get(boss, "/admin/users").body()).contains("otp-badge", "reset-otp");
        assertThat(sessionJson(boss, "DELETE", "/api/admin/users/" + lost.getId() + "/otp", null).statusCode()).isEqualTo(204);
        assertThat(otpEnabled("otp-lost")).isFalse();
        assertThat(lastAudit("ADMIN_OTP_RESET")).containsEntry("TARGET_ID", String.valueOf(lost.getId()));
        login(browser(), "otp-lost", PASSWORD);
    }
}
