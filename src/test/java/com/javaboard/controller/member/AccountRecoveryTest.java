package com.javaboard.controller.member;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.EmailVerificationRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.member.EmailTokens;
import com.javaboard.service.member.MemberMailSettings;
import com.javaboard.service.member.recovery.AccountRecoveryService;
import com.javaboard.service.member.verification.EmailVerificationSettings;
import com.javaboard.support.RecordingMail;
import com.javaboard.support.WithRecordedMail;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.SimpleMailMessage;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Username and password recovery by mail (a recording mail sender instead of SMTP): the pages answer the same for
 * members and strangers, mails go only to active members' own verified addresses at most once a minute (also while
 * email verification is off), and a reset link sets
 * a new password once, within its hour, ending the member's other sessions. Usernames start with "rcv-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@WithRecordedMail
class AccountRecoveryTest extends BoardWebTest {

    private static final String NEW_PASSWORD = "Reset!pass2";

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private com.javaboard.service.member.EmailTokenCleanup cleanup;

    @Autowired
    private EmailTokens emailTokens;

    @Autowired
    private EmailVerificationRepository emailVerifications;

    @BeforeAll
    void seed() {
        transactionTemplate.executeWithoutResult(status -> {
            for (var name : List.of("rcv-member", "rcv-reset", "rcv-blocked", "rcv-unverified", "rcv-daily", "rcv-locked")) {
                var profile = new UserProfile(userRepository.save(new User(name, passwordEncoder.encode(PASSWORD))), name + "닉");
                profile.setEmail(name + "@example.test");
                profile.setEmailVerified(!name.equals("rcv-unverified"));
                entityManager.persist(profile);
            }
            var admin = userRepository.save(new User("rcv-admin", passwordEncoder.encode(PASSWORD)));
            var profile = new UserProfile(admin, "rcv관리자");
            profile.setEmail("rcv-admin@example.test");
            entityManager.persist(profile);
            adminUserRepository.save(new AdminUser(admin, AdminRole.ADMIN));
        });
        jdbcTemplate.update("UPDATE users SET status = 'BLOCKED' WHERE username = 'rcv-blocked'");
        verification("true");
    }

    @Test
    void linksADayPastTheirExpiryAreDroppedEveryNightForEveryAccount() {
        var now = java.time.Instant.now();
        transactionTemplate.executeWithoutResult(status -> {
            var user = userRepository.findByUsername("rcv-unverified").orElseThrow();
            for (var hours : List.of(-30, -20, 5)) {
                entityManager.persist(new com.javaboard.domain.member.EmailVerification(user, "rcv-unverified@example.test",
                        "CLEANUP", "cleanup" + hours, now.plus(java.time.Duration.ofHours(hours))));
            }
        });
        cleanup.run();
        assertThat(jdbcTemplate.queryForList("SELECT token_hash FROM email_verifications WHERE purpose = 'CLEANUP'", String.class))
                .as("expired more than a day ago: gone; expired today or still valid: kept for today's counts")
                .containsExactlyInAnyOrder("cleanup-20", "cleanup5");
        jdbcTemplate.update("DELETE FROM email_verifications WHERE purpose = 'CLEANUP'");
    }

    @AfterAll
    void switchOff() {
        verification("false");
    }

    /** The 가입 이메일 인증 setting; recovery follows mail alone, only verified emails recover an account. */
    private void verification(String on) {
        siteSettings().set(EmailVerificationSettings.ENABLED_KEY, on);
    }

    @BeforeEach
    void clearMail() {
        RecordingMail.clear();
    }

    private String findId(String email) throws Exception {
        return location(submitForm(browser(), "/find-id", "/find-id", Map.of("email", email)));
    }

    private String findPassword(String username, String email) throws Exception {
        return location(submitForm(browser(), "/find-password", "/find-password", Map.of("username", username, "email", email)));
    }

    /** Lets the next mail of the account go out at once (one per minute otherwise). */
    private void waitOver(String username) {
        jdbcTemplate.update("UPDATE email_verifications SET created_at = DATEADD('MINUTE', -2, created_at) "
                + "WHERE user_id = (SELECT id FROM users WHERE username = ?)", username);
    }

    /**
     * Run just after midnight, {@link #waitOver} moves a mail into yesterday, where it stops counting towards the daily
     * limit: moves those of this kind back to the start of today (storage time zone).
     */
    private void keepInToday(String username, String purpose) {
        var userId = jdbcTemplate.queryForObject("SELECT id FROM users WHERE username = ?", Long.class, username);
        var today = emailTokens.startOfToday().plusSeconds(1);
        for (var mail : emailVerifications.findAll()) {
            if (mail.getUser().getId().equals(userId) && mail.getPurpose().equals(purpose)
                    && mail.getCreatedAt().isBefore(today)) {
                jdbcTemplate.update("UPDATE email_verifications SET created_at = DATEADD('SECOND', ?, created_at) WHERE id = ?",
                        Duration.between(mail.getCreatedAt(), today).toSeconds() + 1, mail.getId());
            }
        }
    }

    private static String resetPath(SimpleMailMessage mail) {
        assertThat(RecordingMail.link(mail)).startsWith("https://board.example.test/reset-password?token=");
        return RecordingMail.path(mail);
    }

    private static String token(String resetPath) {
        return resetPath.substring(resetPath.indexOf("token=") + "token=".length());
    }

    @Test
    void theUsernameGoesOnlyToAnActiveMembersOwnEmail() throws Exception {
        assertThat(page(browser(), "/")).contains("href=\"/find-id\"").doesNotContain("(준비 중)");
        assertThat(page(browser(), "/login")).contains("href=\"/find-id\"");
        assertThat(findId("RCV-member@Example.test ")).isEqualTo("/find-id?sent");
        assertThat(RecordingMail.SENT).singleElement().satisfies(mail -> {
            assertThat(mail.getTo()).containsExactly("rcv-member@example.test");
            assertThat(mail.getSubject()).as("the default subject (메일 설정)").isEqualTo("[Javaboard] 아이디 안내 입니다");
            assertThat(mail.getFrom()).isEqualTo("Javaboard <no-reply@example.test>");
            assertThat(mail.getText()).contains("아이디는 rcv-member 입니다", "https://board.example.test/login");
        });
        assertThat(findId("rcv-member@example.test")).as("once a minute").isEqualTo("/find-id?sent");
        for (var email : List.of("nobody@example.test", "rcv-admin@example.test", "rcv-blocked@example.test")) {
            assertThat(findId(email)).as(email).isEqualTo("/find-id?sent");
        }
        assertThat(RecordingMail.SENT).hasSize(1);
        assertThat(page(browser(), "/find-id?sent")).contains("recovery-sent");
        assertThat(submitForm(browser(), "/find-id", "/find-id", Map.of("email", "not-an-email")).body())
                .contains("올바른 이메일");
    }

    @Test
    void aResetLinkSetsANewPasswordOnceAndEndsOtherSessions() throws Exception {
        assertThat(findPassword("rcv-reset", "rcv-member@example.test")).isEqualTo("/find-password?sent");
        assertThat(findPassword("rcv-admin", "rcv-admin@example.test")).isEqualTo("/find-password?sent");
        assertThat(RecordingMail.SENT).as("username and email of different accounts, an administrator").isEmpty();

        var signedIn = member("rcv-reset");
        assertThat(get(signedIn, "/my/profile").statusCode()).isEqualTo(200);
        assertThat(findPassword("rcv-reset", "rcv-reset@example.test")).isEqualTo("/find-password?sent");
        var path = resetPath(RecordingMail.SENT.getFirst());
        var visitor = browser();
        var form = get(visitor, path);
        assertThat(form.headers().firstValue("Referrer-Policy")).hasValue("no-referrer");
        assertThat(form.body()).contains("name=\"token\"", "name=\"passwordConfirm\"", "/site-ui/box-check", "data-box-rule-for=\"password\"", "id=\"reset-notes\"").doesNotContain("reset-invalid");

        var fields = new java.util.HashMap<String, Object>(Map.of("token", token(path), "password", NEW_PASSWORD,
                "passwordConfirm", "Other!pass3"));
        assertThat(submitForm(visitor, path, "/reset-password", fields).body()).contains("name=\"passwordConfirm\"")
                .doesNotContain("reset-invalid");
        fields.put("passwordConfirm", NEW_PASSWORD);
        assertThat(location(submitForm(visitor, path, "/reset-password", fields))).isEqualTo("/login?reset");
        assertThat(lastAudit("MEMBER_PASSWORD_RESET")).isNotNull();

        assertThat(get(signedIn, "/my/profile").statusCode()).as("the other session ended").isEqualTo(302);
        assertThat(loginRedirect(browser(), "rcv-reset", PASSWORD)).contains("error");
        assertThat(loginRedirect(browser(), "rcv-reset", NEW_PASSWORD)).isEqualTo("/");
        assertThat(page(visitor, path)).as("used once").contains("reset-invalid").doesNotContain("name=\"passwordConfirm\"");
    }

    /** Too many wrong passwords is why most members come here: the new one must work at once, not after the lock. */
    @Test
    void aNewPasswordSignsInAtOnceAfterTooManyWrongOnes() throws Exception {
        siteSettings().set("login.max_failures_per_account_ip", 3);
        for (int i = 0; i < 3; i++) {
            loginRedirect(browser(), "rcv-locked", "Wrong!pass" + i);
        }
        jdbcTemplate.update("UPDATE users SET locked_until = ? WHERE username = 'rcv-locked'",
                java.sql.Timestamp.from(java.time.Instant.now().plusSeconds(900)));
        assertThat(loginRedirect(browser(), "rcv-locked", PASSWORD)).startsWith("/login?error=locked");

        assertThat(findPassword("rcv-locked", "rcv-locked@example.test")).isEqualTo("/find-password?sent");
        var path = resetPath(RecordingMail.SENT.getFirst());
        assertThat(location(submitForm(browser(), path, "/reset-password", Map.of("token", token(path),
                "password", NEW_PASSWORD, "passwordConfirm", NEW_PASSWORD)))).isEqualTo("/login?reset");
        assertThat(loginRedirect(browser(), "rcv-locked", NEW_PASSWORD)).isEqualTo("/");
    }

    @Test
    void theAppAsksForTheUsernameAndAResetLinkWithTheSameAnswerForEveryone() throws Exception {
        waitOver("rcv-member");
        waitOver("rcv-reset");
        var found = appCall("POST", "/api/v1/auth/find-username", null, "{\"email\":\"rcv-member@example.test\"}");
        assertThat(found.statusCode()).as(found.body()).isEqualTo(202);
        assertThat(RecordingMail.SENT).singleElement().satisfies(mail -> {
            assertThat(mail.getTo()).containsExactly("rcv-member@example.test");
            assertThat(mail.getText()).contains("아이디는 rcv-member 입니다");
        });
        assertThat(appCall("POST", "/api/v1/auth/find-username", null, "{\"email\":\"nobody@example.test\"}").statusCode())
                .as("a stranger gets the same answer").isEqualTo(202);
        assertThat(appCall("POST", "/api/v1/auth/find-username", null, "{\"email\":\"not-an-email\"}").statusCode())
                .isEqualTo(400);
        assertThat(RecordingMail.SENT).hasSize(1);

        RecordingMail.clear();
        assertThat(appCall("POST", "/api/v1/auth/find-password", null,
                "{\"username\":\"rcv-reset\",\"email\":\"rcv-member@example.test\"}").statusCode())
                .as("username and email of different accounts").isEqualTo(202);
        assertThat(RecordingMail.SENT).isEmpty();
        assertThat(appCall("POST", "/api/v1/auth/find-password", null,
                "{\"username\":\"rcv-reset\",\"email\":\"rcv-reset@example.test\"}").statusCode()).isEqualTo(202);
        assertThat(RecordingMail.SENT).singleElement().satisfies(mail -> {
            assertThat(mail.getTo()).containsExactly("rcv-reset@example.test");
            resetPath(mail);
        });
        assertThat(appCall("POST", "/api/v1/auth/find-password", null, "{\"username\":\"\",\"email\":\"\"}").statusCode())
                .isEqualTo(400);
    }

    @Test
    void onlyTheNewestUnexpiredLinkWorks() throws Exception {
        assertThat(findPassword("rcv-member", "rcv-member@example.test")).isEqualTo("/find-password?sent");
        var first = resetPath(RecordingMail.SENT.getFirst());
        assertThat(findPassword("rcv-member", "rcv-member@example.test")).isEqualTo("/find-password?sent");
        assertThat(RecordingMail.SENT).as("once a minute").hasSize(1);
        waitOver("rcv-member");
        assertThat(findPassword("rcv-member", "rcv-member@example.test")).isEqualTo("/find-password?sent");
        var second = resetPath(RecordingMail.SENT.get(1));
        assertThat(page(browser(), first)).contains("reset-invalid");
        assertThat(page(browser(), second)).doesNotContain("reset-invalid");
        jdbcTemplate.update("UPDATE email_verifications SET expires_at = DATEADD('HOUR', -2, expires_at) WHERE purpose = 'PASSWORD_RESET'");
        assertThat(page(browser(), second)).as("expired").contains("reset-invalid");
        assertThat(page(browser(), "/reset-password?token=made-up")).contains("reset-invalid");
    }

    @Test
    void unverifiedEmailsRecoverNothing() throws Exception {
        assertThat(findId("rcv-unverified@example.test")).isEqualTo("/find-id?sent");
        assertThat(findPassword("rcv-unverified", "rcv-unverified@example.test")).isEqualTo("/find-password?sent");
        assertThat(RecordingMail.SENT).as("same answer, no mail").isEmpty();

        // A link sent while the email was verified stops working once it is not (an administrator reset it, say).
        waitOver("rcv-member");
        assertThat(findPassword("rcv-member", "rcv-member@example.test")).isEqualTo("/find-password?sent");
        assertThat(RecordingMail.SENT).hasSize(1);
        var path = resetPath(RecordingMail.SENT.getFirst());
        jdbcTemplate.update("UPDATE user_profiles SET email_verified = FALSE WHERE email = 'rcv-member@example.test'");
        try {
            assertThat(page(browser(), path)).contains("reset-invalid");
        } finally {
            jdbcTemplate.update("UPDATE user_profiles SET email_verified = TRUE WHERE email = 'rcv-member@example.test'");
            waitOver("rcv-member");
        }
    }

    /** Members verified before (or by their SNS) still recover with verification off; new members cannot verify then. */
    @Test
    void withEmailVerificationOffVerifiedEmailsStillRecover() throws Exception {
        verification("false");
        try {
            assertThat(page(browser(), "/login")).contains("href=\"/find-id\"");
            assertThat(get(browser(), "/find-password").statusCode()).isEqualTo(200);
            waitOver("rcv-member");
            assertThat(findPassword("rcv-member", "rcv-member@example.test")).isEqualTo("/find-password?sent");
            assertThat(findPassword("rcv-unverified", "rcv-unverified@example.test")).isEqualTo("/find-password?sent");
            assertThat(RecordingMail.SENT).singleElement()
                    .satisfies(mail -> assertThat(mail.getTo()).containsExactly("rcv-member@example.test"));
        } finally {
            verification("true");
            waitOver("rcv-member");
        }
    }

    @Test
    void anAccountGetsOnlySoManyMailsOfAKindADayWithTheSameAnswer() throws Exception {
        transactionTemplate.executeWithoutResult(status -> {
            var user = userRepository.findByUsername("rcv-daily").orElseThrow();
            for (int i = 0; i < MemberMailSettings.FIND_USERNAME_LIMIT.defaultValue(); i++) {
                entityManager.persist(new com.javaboard.domain.member.EmailVerification(user, "rcv-daily@example.test",
                        AccountRecoveryService.FIND_USERNAME, "daily" + i, java.time.Instant.now()));
            }
        });
        waitOver("rcv-daily");
        keepInToday("rcv-daily", AccountRecoveryService.FIND_USERNAME);
        assertThat(findId("rcv-daily@example.test")).isEqualTo("/find-id?sent");
        assertThat(RecordingMail.SENT).as("no more today, and the answer does not tell").isEmpty();
        assertThat(findPassword("rcv-daily", "rcv-daily@example.test")).isEqualTo("/find-password?sent");
        assertThat(RecordingMail.SENT).as("the other kind has its own count").hasSize(1);

        jdbcTemplate.update("DELETE FROM email_verifications WHERE token_hash = 'daily0'");
        assertThat(findId("rcv-daily@example.test")).isEqualTo("/find-id?sent");
        assertThat(RecordingMail.SENT).as("one below the limit").hasSize(2);
    }

    @Test
    void administratorsAreToldOnceWhenTheSiteSentManyMailsAndTheMailsKeepGoing() throws Exception {
        waitOver("rcv-member");
        siteSettings().set(MemberMailSettings.DAILY_ALERT.key(), "1");
        try {
            assertThat(findId("rcv-member@example.test")).isEqualTo("/find-id?sent");
            assertThat(findPassword("rcv-member", "rcv-member@example.test")).isEqualTo("/find-password?sent");
            assertThat(RecordingMail.SENT).as("nothing is held back").hasSize(2);
            assertThat(jdbcTemplate.queryForList("SELECT occurrences FROM admin_alerts WHERE kind = 'MAIL_DAILY'", Integer.class))
                    .containsExactly(1);
        } finally {
            siteSettings().set(MemberMailSettings.DAILY_ALERT.key(), "500");
            jdbcTemplate.update("DELETE FROM admin_alerts WHERE kind = 'MAIL_DAILY'");
            waitOver("rcv-member");
        }
    }

    @Test
    void theLimitsAndTheLinksLifetimeAreSettings() throws Exception {
        siteSettings().set(MemberMailSettings.PASSWORD_RESET_LIMIT.key(), "1");
        siteSettings().set(MemberMailSettings.PASSWORD_RESET_HOURS.key(), "3");
        siteSettings().set(MemberMailSettings.RESEND_WAIT.key(), "5");
        try {
            jdbcTemplate.update("DELETE FROM email_verifications WHERE user_id = (SELECT id FROM users WHERE username = 'rcv-member')");
            findPassword("rcv-member", "rcv-member@example.test");
            assertThat(RecordingMail.SENT).singleElement()
                    .satisfies(mail -> assertThat(mail.getText()).contains("링크는 3시간 동안"));
            assertThat(page(browser(), "/find-password?sent")).contains("링크는 3시간 동안");
            var minutes = jdbcTemplate.queryForObject("SELECT DATEDIFF('MINUTE', created_at, expires_at) FROM email_verifications "
                    + "WHERE purpose = 'PASSWORD_RESET' AND user_id = (SELECT id FROM users WHERE username = 'rcv-member')", Integer.class);
            assertThat(minutes).isBetween(179, 181);

            findId("rcv-member@example.test");
            waitOver("rcv-member");
            RecordingMail.clear();
            findId("rcv-member@example.test");
            assertThat(RecordingMail.SENT).as("two minutes are not five").isEmpty();
            waitOver("rcv-member");
            waitOver("rcv-member");
            keepInToday("rcv-member", "PASSWORD_RESET");
            findId("rcv-member@example.test");
            findPassword("rcv-member", "rcv-member@example.test");
            assertThat(RecordingMail.SENT).as("only one reset mail a day").singleElement()
                    .satisfies(mail -> assertThat(mail.getText()).contains("아이디는 rcv-member 입니다"));
        } finally {
            siteSettings().set(MemberMailSettings.PASSWORD_RESET_LIMIT.key(), "10");
            siteSettings().set(MemberMailSettings.PASSWORD_RESET_HOURS.key(), "1");
            siteSettings().set(MemberMailSettings.RESEND_WAIT.key(), "1");
            waitOver("rcv-member");
        }
    }
}
