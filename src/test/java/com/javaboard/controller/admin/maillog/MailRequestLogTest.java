package com.javaboard.controller.admin.maillog;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.mail.MailFailure;
import com.javaboard.domain.maillog.MailRequest;
import com.javaboard.domain.maillog.MailRequestKind;
import com.javaboard.domain.maillog.MailRequestResult;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.maillog.MailRequestRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.mail.MailSettings;
import com.javaboard.service.mailrequest.MailRequests;
import com.javaboard.service.member.reauth.ReauthService;
import com.javaboard.service.outbox.OutboxQueue;
import com.javaboard.support.RecordingMail;
import com.javaboard.support.WithRecordedMail;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.util.Comparator;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The mail request records: every request for a username, a reset link or a 본인 확인 code is kept with its result
 * (sent once the mail server took it, failed and why, held back by a limit, no matching member), the member and IP,
 * and only a hash of the typed address; the admin screen counts them per day and finds them by IP, username or
 * address. Usernames start with "mrl-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@WithRecordedMail
class MailRequestLogTest extends BoardWebTest {

    @Autowired
    private MailRequestRepository requests;

    @Autowired
    private AdminUserRepository adminUsers;

    @Autowired
    private ReauthService reauth;

    @Autowired
    private OutboxQueue outbox;

    @Autowired
    private StorageTimeZone storageTimeZone;

    @BeforeAll
    void seed() {
        transactionTemplate.executeWithoutResult(status -> {
            for (var name : List.of("mrl-member", "mrl-code")) {
                var profile = new UserProfile(userRepository.save(new User(name, passwordEncoder.encode(PASSWORD))), name + "닉");
                profile.setEmail(name + "@example.test");
                profile.setEmailVerified(true);
                entityManager.persist(profile);
            }
            adminUsers.save(new AdminUser(userRepository.save(new User("mrl-admin", passwordEncoder.encode(PASSWORD))),
                    AdminRole.SUPER_ADMIN));
        });
    }

    @BeforeEach
    void clean() {
        RecordingMail.clear();
        requests.deleteAllInBatch();
        jdbcTemplate.update("DELETE FROM email_verifications WHERE user_id IN (SELECT id FROM users WHERE username LIKE 'mrl-%')");
    }

    @AfterEach
    void mailServerBack() {
        siteSettings().set(MailSettings.HOST_KEY, "localhost");
        jdbcTemplate.update("DELETE FROM outbox_jobs");
        jdbcTemplate.update("DELETE FROM admin_alerts WHERE kind = ?", OutboxQueue.DROPPED_ALERT);
    }

    private List<MailRequest> recorded() {
        return requests.findAll().stream().sorted(Comparator.comparing(MailRequest::getId)).toList();
    }

    private Long id(String username) {
        return userRepository.findByUsername(username).orElseThrow().getId();
    }

    private void findPassword(String username, String email) throws Exception {
        assertThat(location(submitForm(browser(), "/find-password", "/find-password",
                Map.of("username", username, "email", email)))).isEqualTo("/find-password?sent");
    }

    @Test
    void everyRecoveryRequestIsKeptWithItsResultButNeverTheAddress() throws Exception {
        findPassword("mrl-member", "mrl-member@example.test");
        findPassword("mrl-member", "mrl-member@example.test");
        findPassword("mrl-member", "someone-else@example.test");
        findPassword("mrl-nobody", "stranger@example.test");
        assertThat(location(submitForm(browser(), "/find-id", "/find-id", Map.of("email", "Stranger@Example.test "))))
                .isEqualTo("/find-id?sent");

        var rows = recorded();
        assertThat(rows).extracting(MailRequest::getKind).containsExactly(MailRequestKind.PASSWORD_RESET,
                MailRequestKind.PASSWORD_RESET, MailRequestKind.PASSWORD_RESET, MailRequestKind.PASSWORD_RESET,
                MailRequestKind.FIND_USERNAME);
        assertThat(rows).extracting(MailRequest::getResult).as("sent, then the wait, then no member twice")
                .containsExactly(MailRequestResult.SENT, MailRequestResult.LIMITED, MailRequestResult.NO_MEMBER,
                        MailRequestResult.NO_MEMBER, MailRequestResult.NO_MEMBER);
        assertThat(rows).extracting(MailRequest::getUserId).as("the account the username names, also with a wrong address")
                .containsExactly(id("mrl-member"), id("mrl-member"), id("mrl-member"), null, null);
        assertThat(rows).extracting(MailRequest::getIpAddress).containsOnly("127.0.0.1");
        assertThat(rows.get(0).getAttempts()).isEqualTo(1);
        assertThat(rows.get(3).getEmailHash()).as("the same address however it was typed")
                .isEqualTo(rows.get(4).getEmailHash()).isEqualTo(MailRequests.emailHash("stranger@example.test"))
                .hasSize(64);
        assertThat(RecordingMail.SENT).hasSize(1);
        var stored = jdbcTemplate.queryForList("SELECT * FROM mail_request_logs").toString();
        assertThat(stored).doesNotContain("example.test", "token", "reset-password");
    }

    @Test
    void aFailedTryKeepsWhyAndTheLastTryGivesUp() throws Exception {
        siteSettings().set(MailSettings.HOST_KEY, RecordingMail.FAILING_HOST);
        findPassword("mrl-member", "mrl-member@example.test");
        assertThat(recorded()).singleElement().satisfies(row -> {
            assertThat(row.getResult()).as("still queued").isEqualTo(MailRequestResult.SENDING);
            assertThat(row.getFailure()).isEqualTo(MailFailure.OTHER);
            assertThat(row.getAttempts()).isEqualTo(1);
        });

        jdbcTemplate.update("UPDATE outbox_jobs SET attempts = 4, next_try_at = next_try_at - INTERVAL '2' MINUTE");
        outbox.work();
        assertThat(recorded()).singleElement().satisfies(row -> {
            assertThat(row.getResult()).isEqualTo(MailRequestResult.FAILED);
            assertThat(row.getFailure()).isEqualTo(MailFailure.OTHER);
            assertThat(row.getAttempts()).isEqualTo(2);
        });
    }

    @Test
    void aCodeALimitRefusedIsKeptThoughTheRequestFails() {
        var member = id("mrl-code");
        transactionTemplate.executeWithoutResult(status -> reauth.sendCode(member));
        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> reauth.sendCode(member)))
                .isInstanceOf(BusinessException.class).hasMessage(ReauthService.CODE_WAIT_MESSAGE);
        assertThat(recorded()).extracting(MailRequest::getKind).containsOnly(MailRequestKind.REAUTH_CODE);
        assertThat(recorded()).extracting(MailRequest::getResult)
                .containsExactly(MailRequestResult.SENT, MailRequestResult.LIMITED);
        assertThat(recorded()).extracting(MailRequest::getUserId).containsOnly(member);
    }

    @Test
    void administratorsCountRequestsPerDayAndFindThemByIpUsernameOrAddress() throws Exception {
        findPassword("mrl-member", "mrl-member@example.test");
        findPassword("mrl-nobody", "stranger@example.test");
        findPassword("mrl-nobody", "stranger@example.test");

        var admin = browser();
        login(admin, "mrl-admin", PASSWORD);
        var page = get(admin, "/admin/mail-requests");
        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.body()).contains("메일 요청 기록", "일별 통계", "비밀번호 재설정", "많이 요청한 IP", "127.0.0.*",
                "mr********", "맞는 회원 없음", "보냄", "이 기간 요청 3회", ">24</span>개월 동안 보관합니다")
                .doesNotContain("stranger@example.test", "mrl-member", "127.0.0.1");

        var byAddress = submitForm(admin, "/admin/mail-requests", "/admin/mail-requests",
                Map.of("field", "email", "value", "Stranger@example.test"));
        assertThat(byAddress.statusCode()).isEqualTo(200);
        assertThat(byAddress.body()).contains("요청 2회", "맞는 회원 없음 2", "가입하지 않은 주소도 셉니다")
                .doesNotContain("많이 요청한 IP");

        assertThat(search(admin, "username", "mrl-member")).contains("요청 1회", "보냄 1");
        assertThat(search(admin, "username", "mrl-member닉"))
                .as("by nickname").contains("요청 1회", "보냄 1").doesNotContain("그런 닉네임");
        assertThat(search(admin, "username", "mrl-nobody")).contains("그런 닉네임이나 아이디의 회원이 없습니다", "요청 0회");
        assertThat(search(admin, "ip", "127.0.0.1")).contains("요청 3회");

        // The links of the top lists name a record, not its value.
        var record = recorded().getFirst().getId();
        assertThat(get(admin, "/admin/mail-requests?field=username&same=" + record).body())
                .contains("회원 mr********", "요청 1회", "name=\"same\" value=\"" + record + "\"").doesNotContain("mrl-member");
        assertThat(get(admin, "/admin/mail-requests?field=ip&same=" + record).body())
                .contains("IP 127.0.0.*", "요청 3회").doesNotContain("127.0.0.1");
        assertThat(get(admin, "/admin/mail-requests?field=ip&same=" + Long.MAX_VALUE).statusCode()).isEqualTo(404);
        assertThat(get(admin, "/admin/mail-requests?field=email&value=stranger@example.test").body())
                .as("a value in a link is not searched: the form posts it").contains("이 기간 요청 3회");
    }

    @Test
    void allThatIsKeptIsShownAtOnceAndAMistypedYearShowsNoMore() throws Exception {
        findPassword("mrl-nobody", "stranger@example.test");
        var today = LocalDate.now(storageTimeZone.zone());
        jdbcTemplate.update("UPDATE mail_request_logs SET created_at = ?", today.minusMonths(23).atTime(12, 0));

        var admin = browser();
        login(admin, "mrl-admin", PASSWORD);
        assertThat(get(admin, "/admin/mail-requests").body()).contains("이 기간 요청 0회").doesNotContain("최대 366일");
        for (var from : List.of(today.minusMonths(24).toString(), "0026-01-01")) {
            var whole = get(admin, "/admin/mail-requests?from=" + from).body();
            assertThat(whole).as(from).contains("이 기간 요청 1회");
            assertThat(whole.split("class=\"mail-day-row\"", -1)).as(from).hasSizeBetween(730, 800);
        }
    }

    private String search(HttpClient admin, String field, String value) throws Exception {
        return submitForm(admin, "/admin/mail-requests", "/admin/mail-requests", Map.of("field", field, "value", value)).body();
    }
}
