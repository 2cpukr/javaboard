package com.javaboard.controller.admin.maillog;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.mail.MailFailure;
import com.javaboard.domain.maillog.MailRequest;
import com.javaboard.domain.maillog.MailRequestKind;
import com.javaboard.domain.maillog.MailRequestResult;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.maillog.MailRequestRepository;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.service.mail.MailSettings;
import com.javaboard.service.mailrequest.MailRequests;
import com.javaboard.service.member.reauth.ReauthService;
import com.javaboard.service.outbox.OutboxQueue;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.support.RecordingMail;
import com.javaboard.support.WithRecordedMail;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The mail request records: every request for a username, a reset link or a 본인 확인 code is kept with its result
 * (sent once the mail server took it, failed and why, held back by a limit, no matching member), the member and IP,
 * a hash of the typed address, and its domain only when the mail did not arrive. One admin screen counts them per day, the
 * other finds them by domain, IP, username or address and blocks a domain. Usernames start with "mrl-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@WithRecordedMail
class MailRequestLogTest extends BoardWebTest {

    @Autowired
    private MailRequestRepository requests;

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
        });
        members().admin("mrl-admin", PASSWORD, AdminRole.SUPER_ADMIN);
        siteSettings().keep(AdminListSettings.PAGE_SIZE_KEY);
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
        assertThat(stored).as("not even the domain of a mail that arrived or was never made").doesNotContain("example.test", "token", "reset-password");
    }

    @Test
    void aFailedTryKeepsWhyAndTheLastTryGivesUp() throws Exception {
        siteSettings().set(MailSettings.HOST_KEY, RecordingMail.FAILING_HOST);
        findPassword("mrl-member", "mrl-member@example.test");
        assertThat(recorded()).singleElement().satisfies(row -> {
            assertThat(row.getResult()).as("still queued").isEqualTo(MailRequestResult.SENDING);
            assertThat(row.getEmailDomain()).as("it may still arrive").isNull();
            assertThat(row.getFailure()).isEqualTo(MailFailure.OTHER);
            assertThat(row.getAttempts()).isEqualTo(1);
        });

        jdbcTemplate.update("UPDATE outbox_jobs SET attempts = 4, next_try_at = next_try_at - INTERVAL '2' MINUTE");
        outbox.work();
        assertThat(recorded()).singleElement().satisfies(row -> {
            assertThat(row.getResult()).isEqualTo(MailRequestResult.FAILED);
            assertThat(row.getFailure()).isEqualTo(MailFailure.OTHER);
            assertThat(row.getAttempts()).isEqualTo(2);
            assertThat(row.getEmailDomain()).isEqualTo("example.test");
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

    /** A record whose mail came back from {@code domain}. */
    private MailRequest bounced(String domain) {
        var row = requests.save(new MailRequest(MailRequestKind.VERIFY_EMAIL, MailRequestResult.SENDING, null, null, "203.0.113.70"));
        transactionTemplate.executeWithoutResult(status -> requests.bounced(row.getId(), row.getCreatedAt(), MailRequestResult.BOUNCED,
                MailFailure.NO_ADDRESS, domain, Instant.now()));
        return row;
    }

    private HttpClient admin() throws Exception {
        var admin = browser();
        login(admin, "mrl-admin", PASSWORD);
        return admin;
    }

    @Test
    void administratorsCountRequestsPerDayAndWhoAsksMost() throws Exception {
        findPassword("mrl-member", "mrl-member@example.test");
        findPassword("mrl-nobody", "stranger@example.test");
        findPassword("mrl-nobody", "stranger@example.test");

        var admin = admin();
        var page = get(admin, "/admin/mail-request-stats").body();
        assertThat(page).contains("메일 요청 통계", "일별 통계", "비밀번호 재설정", "많이 요청한 IP", "127.0.0.*", "mr********",
                ">24</span>개월 동안 보관합니다").doesNotContain("mrl-member", "127.0.0.1", "stranger");
        assertThat(dayTotals(page)).first().isEqualTo("3");
        assertThat(dayTotals(get(admin, "/admin/mail-request-stats?kind=find_username").body())).first().isEqualTo("0");

        // The links of the top lists open all records of that one, not only those that did not arrive.
        var links = Pattern.compile("href=\"(/admin/mail-requests\\?from=[^\"]+)\"").matcher(page).results()
                .map(link -> link.group(1).replace("&amp;", "&")).toList();
        assertThat(links).hasSize(2);
        assertThat(get(admin, links.get(0)).body()).contains("총 3건", "placeholder=\"127.0.0.*\"").doesNotContain("127.0.0.1");
        assertThat(get(admin, links.get(1)).body()).contains("총 1건", "placeholder=\"mr********\"").doesNotContain("mrl-member");
    }

    private static List<String> dayTotals(String page) {
        return Pattern.compile("mail-day-total[^>]*>\\s*<span>([\\d,]+)<").matcher(page).results().map(found -> found.group(1)).toList();
    }

    @Test
    void theRecordsBeginWithTheMailsThatDidNotArrive() throws Exception {
        findPassword("mrl-nobody", "stranger@example.test");
        bounced("mailinator.example");
        bounced("yopmail.example");

        var admin = admin();
        assertThat(get(admin, "/admin/mail-requests").body()).contains("메일 요청 기록", "총 2건", "없는 주소", "mailinator.example",
                "yopmail.example", "도메인 차단", ">24</span>개월 동안 보관합니다").doesNotContain("일별 통계", "맞는 회원 없음");
        assertThat(get(admin, "/admin/mail-requests?result=all").body()).contains("총 3건", "맞는 회원 없음").doesNotContain("stranger", "example.test");
        assertThat(get(admin, "/admin/mail-requests?result=failed").body()).contains("총 0건", "문제 있는 메일이 없습니다");
        assertThat(get(admin, "/admin/mail-requests?kind=find_username").body()).contains("총 0건");
    }

    @Test
    void administratorsFindRecordsWithoutTheValueInALink() throws Exception {
        findPassword("mrl-member", "mrl-member@example.test");
        findPassword("mrl-nobody", "stranger@example.test");
        findPassword("mrl-nobody", "stranger@example.test");
        bounced("mail.qwer.example");

        var admin = admin();
        assertThat(search(admin, "email", "Stranger@example.test")).contains("총 2건", "찾은 주소").doesNotContainIgnoringCase("stranger");
        assertThat(search(admin, "username", "mrl-member")).contains("총 1건").doesNotContain("mrl-member");
        assertThat(search(admin, "username", "mrl-member닉")).as("by nickname").contains("총 1건").doesNotContain("mrl-member");
        assertThat(search(admin, "ip", "127.0.0.1")).contains("총 3건").doesNotContain("127.0.0.1");
        assertThat(search(admin, "domain", "someone@Qwer.example")).as("a part of it, of a whole address too")
                .contains("총 1건", "value=\"Qwer.example\"").doesNotContain("someone");
        assertThat(search(admin, "domain", "_")).contains("총 0건");

        // Nobody asked with it: no record to name, so the page answers the form itself.
        var nobody = submitForm(admin, "/admin/mail-requests", "/admin/mail-requests",
                Map.of("field", "username", "value", "mrl-nobody", "result", "all"));
        assertThat(nobody.statusCode()).isEqualTo(200);
        assertThat(nobody.body()).contains("총 0건", "value=\"mrl-nobody\"");
        assertThat(get(admin, "/admin/mail-requests?field=ip&same=" + Long.MAX_VALUE).statusCode()).isEqualTo(404);
        assertThat(get(admin, "/admin/mail-requests?field=email&result=all&value=stranger@example.test").body())
                .as("a value in a link is not searched: the form posts it").contains("총 4건");
    }

    @Test
    void recordsPastTheFirstPageKeepTheSearch() throws Exception {
        for (int number = 0; number < 45; number++) {
            bounced(number % 2 == 0 ? "even.example" : "odd.example");
        }
        siteSettings().set(AdminListSettings.PAGE_SIZE_KEY, "10");
        try {
            var admin = admin();
            var first = search(admin, "domain", "even");
            assertThat(first).contains("총 23건").doesNotContain("odd.example");
            var next = Pattern.compile("href=\"([^\"]+page=3)\"").matcher(first).results().map(link -> link.group(1).replace("&amp;", "&")).findFirst();
            assertThat(next).hasValueSatisfying(link -> assertThat(link).contains("domain=even", "result=all"));
            var last = get(admin, next.orElseThrow()).body();
            assertThat(last.split("class=\"mail-request-row", -1)).hasSize(4);
            assertThat(last).contains("총 23건").doesNotContain("odd.example");
        } finally {
            siteSettings().set(AdminListSettings.PAGE_SIZE_KEY, String.valueOf(AdminListSettings.DEFAULT_PAGE_SIZE));
        }
    }

    @Test
    void aDomainIsBlockedFromItsRow() throws Exception {
        var row = bounced("mrl-trash.example");
        members().member("mrl-trash", PASSWORD, "도메인쓰는회원");
        jdbcTemplate.update("UPDATE user_profiles SET email = 'A@sub.mrl-trash.example' WHERE nickname = '도메인쓰는회원'");
        var admin = admin();
        var page = get(admin, "/admin/mail-requests").body();
        assertThat(page).contains("data-id=\"mrl-trash.example\"", "data-reason=\"되돌아온 메일: 없는 주소\"");
        assertThat(membersUsing("mrl-admin", "mrl-trash.example").body()).isEqualTo("{\"count\":1}");
        assertThat(membersUsing("mrl-admin", "trash.example").body()).as("another domain").isEqualTo("{\"count\":0}");
        assertThat(membersUsing("mrl-admin", "%25").statusCode()).isEqualTo(400);

        var blocked = sendJson("POST", "/api/admin/email-domain-blocks", "mrl-admin", PASSWORD,
                "{\"domains\":\"mrl-trash.example\",\"reason\":\"되돌아온 메일: 없는 주소\"}");
        assertThat(blocked.statusCode()).isEqualTo(201);
        try {
            assertThat(get(admin, "/admin/mail-requests").body()).contains("차단됨").doesNotContain("data-id=\"mrl-trash.example\"");
            assertThat(get(admin, "/admin/email-domain-blocks").body()).contains("되돌아온 메일: 없는 주소");
        } finally {
            jdbcTemplate.update("DELETE FROM access_blocks WHERE block_value = 'mrl-trash.example'");
            requests.deleteById(row.getId());
        }
    }

    private HttpResponse<String> membersUsing(String admin, String domain) throws Exception {
        return send(request("/api/admin/email-domain-blocks/members?domain=" + domain, admin, PASSWORD).header("Accept", "application/json"));
    }

    @Test
    void onlyWhoMayBlockDomainsIsOfferedIt() throws Exception {
        bounced("mailinator.example");
        var reader = members().admin("mrl-reader", PASSWORD, AdminRole.ADMIN);
        aclPolicyRepository.save(AclPolicy.allow(AdminMenuAccess.RESOURCE_TYPE, "mail-requests", AclPermission.READ,
                AclSubjectType.ADMIN, String.valueOf(reader.getId())));
        var browser = browser();
        login(browser, "mrl-reader", PASSWORD);
        assertThat(get(browser, "/admin/mail-requests").body()).contains("mailinator.example").doesNotContain("block-domain", "block-dialog");
        assertThat(membersUsing("mrl-reader", "test.com").statusCode()).isEqualTo(403);
    }

    @Test
    void allThatIsKeptIsShownAtOnceAndAMistypedYearShowsNoMore() throws Exception {
        findPassword("mrl-nobody", "stranger@example.test");
        var today = LocalDate.now(storageTimeZone.zone());
        jdbcTemplate.update("UPDATE mail_request_logs SET created_at = ?", today.minusMonths(23).atTime(12, 0));

        var admin = admin();
        assertThat(dayTotals(get(admin, "/admin/mail-request-stats").body())).containsOnly("0").hasSize(7);
        for (var from : List.of(today.minusMonths(24).toString(), "0026-01-01")) {
            assertThat(dayTotals(get(admin, "/admin/mail-request-stats?from=" + from).body())).as(from).hasSizeBetween(730, 800).containsOnlyOnce("1");
            assertThat(get(admin, "/admin/mail-requests?result=all&from=" + from).body()).as(from).contains("총 1건");
        }
    }

    /** The page the search form leads to, whose address does not hold the value. */
    private String search(HttpClient admin, String field, String value) throws Exception {
        var to = location(submitForm(admin, "/admin/mail-requests", "/admin/mail-requests",
                Map.of("field", field, "value", value, "result", "all")));
        assertThat(to).startsWith("/admin/mail-requests?");
        if (!field.equals("domain")) {
            assertThat(to).contains("same=").doesNotContain("value", value);
        }
        return get(admin, to).body();
    }
}
