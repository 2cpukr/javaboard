package com.javaboard.controller.member;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.repository.member.EmailVerificationRepository;
import com.javaboard.service.member.EmailTokens;
import com.javaboard.service.member.level.MemberLevels;
import com.javaboard.service.member.MemberMailSettings;
import com.javaboard.service.member.verification.EmailVerificationService;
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

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Email verification at sign-up (a recording mail sender instead of SMTP): with it switched on a new member starts at
 * level 1 and gets the administrators' template with a link; opening the link verifies nothing until its button is
 * pressed, which verifies the email and raises the member to level 2, once. Changing the email drops a level-2 member
 * back to 1, a member held at level 1 only verifies the address, and the mail can be asked for again once a minute,
 * a few times a day. Usernames start with "evf-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@WithRecordedMail
class EmailVerificationTest extends BoardWebTest {

    private static final String WAIT = "방금 인증 메일을 보냈습니다\\. (\\d{1,2}초|1분) 뒤에 다시 보낼 수 있습니다\\.";

    @Autowired
    private EmailTokens emailTokens;

    @Autowired
    private EmailVerificationRepository emailVerifications;


    @BeforeAll
    void switchOn() {
        setting(EmailVerificationSettings.ENABLED_KEY, "true");
        setting(EmailVerificationSettings.HOURS_KEY, "24");
        setting(EmailVerificationSettings.SUBJECT_KEY, "[{사이트이름}] 메일 확인");
        setting(EmailVerificationSettings.BODY_KEY, "{사이트이름} 가입을 확인하려면 {유효시간}시간 안에 여세요.\n{인증링크}");
    }

    @AfterAll
    void switchOff() {
        setting(EmailVerificationSettings.ENABLED_KEY, "false");
    }

    @BeforeEach
    void clearMail() {
        RecordingMail.clear();
    }

    private void setting(String key, String value) {
        siteSettings().set(key, value);
    }

    private String register(String username) throws Exception {
        return location(submitForm(browser(), "/register", "/register",
                signUpFields(username, PASSWORD, username + "-닉", username + "@example.test")));
    }

    private Map<String, Object> state(String username) {
        return jdbcTemplate.queryForMap("SELECT u.member_level, u.signup_pending, p.email_verified, p.email_verified_at FROM users u "
                + "JOIN user_profiles p ON p.user_id = u.id WHERE u.username = ?", username);
    }

    /** Presses 인증하기 for the mail's link: where it redirects, or null when the link no longer works. */
    private String confirm(SimpleMailMessage mail) throws Exception {
        var path = RecordingMail.path(mail);
        var response = submitForm(browser(), "/login", EmailVerificationService.PATH,
                Map.of("token", path.substring(path.indexOf("token=") + "token=".length())));
        if (response.statusCode() == 200) {
            assertThat(response.body()).contains(EmailVerificationService.LINK_INVALID);
            return null;
        }
        return location(response);
    }

    /**
     * Makes the member's mails two minutes older, so the one-minute wait is over, but never older than the start of
     * today (storage time zone): run just after midnight, a mail moved into yesterday would stop counting towards the
     * daily limit. In the first minute of the day the wait would still be on for such a mail, so that minute is sat out.
     */
    private void waitOver(String username) throws InterruptedException {
        var userId = jdbcTemplate.queryForObject("SELECT id FROM users WHERE username = ?", Long.class, username);
        var earliest = emailTokens.startOfToday().plusSeconds(1);
        var early = Duration.between(Instant.now(), earliest.plusSeconds(61));
        if (early.isPositive()) {
            Thread.sleep(early);
        }
        for (var mail : emailVerifications.findAll()) {
            if (!mail.getUser().getId().equals(userId)) {
                continue;
            }
            var seconds = Math.clamp(Duration.between(earliest, mail.getCreatedAt()).getSeconds(), 0, 120);
            jdbcTemplate.update("UPDATE email_verifications SET created_at = DATEADD('SECOND', ?, created_at) WHERE id = ?",
                    -seconds, mail.getId());
        }
    }

    private String changeEmail(HttpClient client, String email) throws Exception {
        return location(submitForm(client, "/my/profile", "/my/email", Map.of("edit", "email", "email", email)));
    }

    @Test
    void aNewMemberStartsAtLevelOneAndTheConfirmedLinkRaisesThemOnce() throws Exception {
        assertThat(register("evf-new")).isEqualTo("/login?registered&verify");
        assertThat(get(browser(), "/login?registered&verify").body()).contains("인증 링크를 열어 인증하세요.");
        assertThat(state("evf-new")).containsEntry("MEMBER_LEVEL", MemberLevels.VISITOR)
                .containsEntry("EMAIL_VERIFIED", false).containsEntry("SIGNUP_PENDING", true);
        assertThat(RecordingMail.SENT).singleElement().satisfies(mail -> {
            assertThat(mail.getTo()).containsExactly("evf-new@example.test");
            assertThat(mail.getSubject()).isEqualTo("[Javaboard] 메일 확인");
            assertThat(mail.getText()).startsWith("Javaboard 가입을 확인하려면 24시간 안에 여세요.\n")
                    .doesNotContain("evf-new-닉", "{");
            assertThat(RecordingMail.link(mail)).startsWith("https://board.example.test/verify-email?token=");
        });
        var mail = RecordingMail.SENT.getFirst();

        var opened = get(browser(), RecordingMail.path(mail)).body();
        assertThat(opened).contains("인증하기", "name=\"token\"", "content=\"noindex\"");
        assertThat(state("evf-new")).containsEntry("EMAIL_VERIFIED", false);

        assertThat(confirm(mail)).isEqualTo("/verify-email?done");
        assertThat(state("evf-new")).containsEntry("MEMBER_LEVEL", MemberLevels.NEW_MEMBER)
                .containsEntry("SIGNUP_PENDING", false)
                .containsEntry("EMAIL_VERIFIED", true);
        assertThat(state("evf-new").get("EMAIL_VERIFIED_AT")).isNotNull();
        assertThat(lastAudit("MEMBER_EMAIL_VERIFY")).extractingByKey("DETAIL").asString().contains("level=2");

        assertThat(get(browser(), RecordingMail.path(mail)).body()).contains("verify-invalid")
                .doesNotContain("name=\"token\"");
        var reused = confirm(mail);
        assertThat(reused).isNull();
        assertThat(get(browser(), "/verify-email?token=nonsense").body()).contains(EmailVerificationService.LINK_INVALID);
    }

    @Test
    void changingTheEmailDropsALevelTwoMemberUntilTheNewAddressIsVerified() throws Exception {
        register("evf-change");
        confirm(RecordingMail.SENT.getFirst());
        RecordingMail.clear();
        var client = confirmedMember("evf-change");
        assertThat(get(client, "/my/profile").body()).doesNotContain("id=\"email-verification\"");

        assertThat(changeEmail(client, "evf-change2@example.test")).isEqualTo("/my/profile?verificationSent=new");
        assertThat(get(client, "/my/profile?verificationSent=new").body()).contains("새 주소로 인증 메일을 보냈습니다.");
        assertThat(changeEmail(client, "evf-change2@example.test")).as("the same address once more: no mail went")
                .isEqualTo("/my/profile?saved");
        assertThat(state("evf-change")).containsEntry("MEMBER_LEVEL", MemberLevels.VISITOR)
                .containsEntry("EMAIL_VERIFIED", false).containsEntry("SIGNUP_PENDING", false);
        for (var page : List.of("/my", "/my/profile")) {
            assertThat(get(client, page).body()).as(page).contains("id=\"email-verification\"");
        }
        var mail = RecordingMail.to("evf-change2@example.test");
        assertThat(RecordingMail.to("evf-change@example.test").getSubject()).as("the old address is told")
                .contains("이메일 주소가 변경되었습니다");

        assertThat(changeEmail(client, "evf-change3@example.test")).isEqualTo("/my/profile?verificationSent=new");
        assertThat(confirm(mail)).as("the link of the old address").isNull();
        assertThat(state("evf-change")).containsEntry("EMAIL_VERIFIED", false);

        // The address was corrected before it was verified: the level lost by changing it still comes back.
        confirm(RecordingMail.to("evf-change3@example.test"));
        assertThat(state("evf-change")).containsEntry("MEMBER_LEVEL", MemberLevels.NEW_MEMBER)
                .containsEntry("EMAIL_VERIFIED", true).containsEntry("SIGNUP_PENDING", false);
    }

    @Test
    void askingAgainAfterTheOldLinksWereCleanedUpStillRaisesTheMember() throws Exception {
        register("evf-late");
        register("evf-latechange");
        confirm(RecordingMail.to("evf-latechange@example.test"));
        changeEmail(confirmedMember("evf-latechange"), "evf-latechange2@example.test");
        for (var username : List.of("evf-late", "evf-latechange")) {
            // Two days later: the links expired and the nightly cleanup dropped them.
            jdbcTemplate.update("DELETE FROM email_verifications WHERE user_id = (SELECT id FROM users WHERE username = ?)", username);
            RecordingMail.clear();
            assertThat(location(submitForm(member(username), "/my/profile", "/my/email-verification", Map.of())))
                    .isEqualTo("/my/profile?verificationSent");
            confirm(RecordingMail.SENT.getFirst());
            assertThat(state(username)).as(username).containsEntry("MEMBER_LEVEL", MemberLevels.NEW_MEMBER)
                    .containsEntry("EMAIL_VERIFIED", true).containsEntry("SIGNUP_PENDING", false);
        }
    }

    @Test
    void aNewMemberWhoCorrectsAMistypedEmailStillFinishesTheSignUp() throws Exception {
        register("evf-typo");
        RecordingMail.clear();
        changeEmail(confirmedMember("evf-typo"), "evf-typo2@example.test");
        assertThat(state("evf-typo")).containsEntry("SIGNUP_PENDING", true);

        confirm(RecordingMail.to("evf-typo2@example.test"));
        assertThat(state("evf-typo")).containsEntry("MEMBER_LEVEL", MemberLevels.NEW_MEMBER)
                .containsEntry("EMAIL_VERIFIED", true).containsEntry("SIGNUP_PENDING", false);
    }

    @Test
    void aMemberHeldAtLevelOneVerifiesTheAddressWithoutRising() throws Exception {
        register("evf-held");
        confirm(RecordingMail.SENT.getFirst());
        jdbcTemplate.update("UPDATE users SET member_level = 1 WHERE username = 'evf-held'");
        RecordingMail.clear();
        var client = confirmedMember("evf-held");
        changeEmail(client, "evf-held2@example.test");

        confirm(RecordingMail.to("evf-held2@example.test"));
        assertThat(state("evf-held")).containsEntry("MEMBER_LEVEL", MemberLevels.VISITOR)
                .containsEntry("EMAIL_VERIFIED", true);
        assertThat(lastAudit("MEMBER_EMAIL_VERIFY").get("DETAIL")).asString().doesNotContain("level=");
    }

    @Test
    void theMailGoesAgainOnceAMinuteAndAFewTimesADay() throws Exception {
        register("evf-resend");
        var client = confirmedMember("evf-resend");
        var resend = "/my/email-verification";
        assertThat(location(submitForm(client, "/my/profile", resend, Map.of())))
                .isEqualTo("/my/profile");
        assertThat(get(client, "/my/profile").body()).containsPattern(WAIT).doesNotContain("id=\"verification-refused\"");
        assertThat(get(client, "/my/profile").body()).as("said once").doesNotContainPattern(WAIT);
        // Asked on 마이페이지, it answers there.
        assertThat(location(submitForm(client, "/my", resend, Map.of("home", "true")))).isEqualTo("/my");
        assertThat(get(client, "/my").body()).containsPattern(WAIT);
        for (int sent = 1; sent < MemberMailSettings.VERIFICATION_LIMIT.defaultValue(); sent++) {
            waitOver("evf-resend");
            assertThat(location(submitForm(client, "/my/profile", resend, Map.of())))
                    .isEqualTo("/my/profile?verificationSent");
        }
        waitOver("evf-resend");
        assertThat(location(submitForm(client, "/my/profile", resend, Map.of())))
                .isEqualTo("/my/profile");
        assertThat(get(client, "/my/profile").body()).contains("id=\"verification-refused\"", EmailVerificationService.DAILY);
        assertThat(RecordingMail.SENT).hasSize(MemberMailSettings.VERIFICATION_LIMIT.defaultValue());

        var latest = RecordingMail.SENT.getLast();
        assertThat(confirm(RecordingMail.SENT.getFirst())).as("an older link").isNull();
        assertThat(confirm(latest)).isEqualTo("/verify-email?done");
        assertThat(state("evf-resend")).containsEntry("MEMBER_LEVEL", MemberLevels.NEW_MEMBER);
        assertThat(location(submitForm(client, "/my/profile", resend, Map.of())))
                .isEqualTo("/my/profile");
        assertThat(get(client, "/my/profile").body()).contains(EmailVerificationService.NOT_NEEDED);
    }

    @Test
    void anEmailChangedAfterTheDaysMailsWereUsedUpIsSavedAndSaysThatNoMailWent() throws Exception {
        register("evf-used");
        var client = confirmedMember("evf-used");
        for (int sent = 1; sent < MemberMailSettings.VERIFICATION_LIMIT.defaultValue(); sent++) {
            assertThat(changeEmail(client, "evf-used" + sent + "@example.test")).isEqualTo("/my/profile?verificationSent=new");
        }
        RecordingMail.clear();
        assertThat(changeEmail(client, "evf-usedup@example.test")).isEqualTo("/my/profile?saved");
        assertThat(get(client, "/my/profile?saved").body()).contains("evf-usedup@example.test", EmailVerificationService.DAILY)
                .doesNotContain("인증 메일을 보냈습니다.");
        assertThat(RecordingMail.SENT).noneMatch(mail -> mail.getText().contains(EmailVerificationService.PATH));
    }

    @Test
    void theMailSaysWhenItMayGoAgain() {
        assertThat(EmailVerificationService.waitMessage(Duration.ofMillis(42_100))).contains(" 43초 뒤에");
        assertThat(EmailVerificationService.waitMessage(Duration.ZERO)).contains(" 1초 뒤에");
        assertThat(EmailVerificationService.waitMessage(Duration.ofSeconds(60))).contains(" 1분 뒤에");
        assertThat(EmailVerificationService.waitMessage(Duration.ofSeconds(61))).contains(" 2분 뒤에");
    }

    /** The confirmed link's page leads on: a visitor to the sign-in, whoever is signed in to the front page, a spent link to 내 정보. */
    @Test
    void theLinksPageLeadsOn() throws Exception {
        register("evf-page");
        assertThat(get(browser(), "/verify-email?done").body()).contains("이메일 인증을 마쳤습니다", "로그인하기").doesNotContain("쓸 수 없는 링크");
        assertThat(get(member("evf-page"), "/verify-email?done").body()).contains("홈으로").doesNotContain("로그인하기");
        assertThat(get(browser(), "/verify-email?token=spent").body()).contains("쓸 수 없는 링크입니다", "내 정보로 가기")
                .doesNotContain("인증하기</button>");
    }
}
