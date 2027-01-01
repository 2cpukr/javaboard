package com.javaboard.controller.admin.addressview;

import com.javaboard.domain.attachment.AccessType;
import com.javaboard.domain.attachment.ArticleAttachment;
import com.javaboard.domain.attachment.AttachmentDownload;
import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.audit.AuditOrigin;
import com.javaboard.domain.audit.BoardAuditLog;
import com.javaboard.domain.audit.MemberAuditLog;
import com.javaboard.domain.audit.SecurityAuditLog;
import com.javaboard.domain.errorlog.NotFoundLog;
import com.javaboard.domain.errorlog.ServerError;
import com.javaboard.domain.maillog.MailRequest;
import com.javaboard.domain.maillog.MailRequestKind;
import com.javaboard.domain.maillog.MailRequestResult;
import com.javaboard.domain.mcp.McpUsage;
import com.javaboard.domain.member.User;
import com.javaboard.domain.ratelimit.RateLimitArea;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.service.member.OpenedPersonal;
import com.javaboard.service.ratelimit.RateLimitRecorder;
import com.javaboard.service.ratelimit.RequestSender;
import com.javaboard.support.WebIntegrationTest;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.regex.Pattern;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/** "IP 모아 보기": what one IP address left in every record, for who may see it. Usernames start with "ipview-". */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AddressOverviewTest extends WebIntegrationTest {

    private static final String PASSWORD = "IpView!pass1";
    private static final String ADMIN = "ipview-admin";
    /** May look at the throttling records only. */
    private static final String READER = "ipview-reader";
    private static final String OFFICE = "198.19.7.60";
    private static final String ROBOT = "198.19.7.35";
    private static final String GPT_BOT = "Mozilla/5.0 AppleWebKit/537.36 (KHTML, like Gecko; compatible; GPTBot/1.3; +https://openai.com/gptbot)";
    private static final String CHROME = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36";
    private static final String FIREFOX = "Mozilla/5.0 (X11; Linux x86_64; rv:146.0) Gecko/20100101 Firefox/146.0";
    private static final Pattern LINK = Pattern.compile("href=\"(/admin/[^\"]*same=\\d+)\"");

    @Autowired private EntityManager entityManager;
    @Autowired private TransactionTemplate transaction;
    @Autowired private RateLimitRecorder recorder;
    @Autowired private OpenedPersonal opened;

    @BeforeAll
    void seed() {
        menuAdmin(ADMIN, PASSWORD);
        var reader = members().admin(READER, PASSWORD, AdminRole.ADMIN);
        var first = members().member("ipview-one", PASSWORD, "모아보기하나");
        var second = members().member("ipview-two", PASSWORD, "모아보기둘");
        var third = members().member("ipview-three", PASSWORD, "모아보기셋");
        recorder.wentOver(RateLimitArea.WEB, ROBOT, null, Duration.ofMinutes(5));
        for (int i = 0; i < 3; i++) {
            recorder.refused(RateLimitArea.WEB, ROBOT, null, new RequestSender(GPT_BOT, "/boards/ipview"));
        }
        recorder.refused(RateLimitArea.WEB, ROBOT, null, new RequestSender(GPT_BOT, "/marketing/7/abcdefghijklmnopqrstuvwxyz012345"));
        recorder.wentOver(RateLimitArea.SIGN_IN, OFFICE, null, Duration.ofMinutes(15));
        transaction.executeWithoutResult(status -> {
            entityManager.persist(AclPolicy.allow(AdminMenuAccess.RESOURCE_TYPE, "rate-limits", AclPermission.READ,
                    AclSubjectType.ADMIN, String.valueOf(reader.getId())));
            var today = LocalDate.now(ZoneOffset.UTC);
            var now = Instant.now();
            save(new NotFoundLog(ROBOT, today, 404, false, 37, "/ipview-robots2.txt", GPT_BOT, now.minus(2, ChronoUnit.DAYS), now));
            save(new NotFoundLog(ROBOT, today, 404, true, 2, "/admin/ipview", GPT_BOT, now, now));

            for (var member : List.of(first, second)) {
                save(new SecurityAuditLog(user(member), AuditAction.SOCIAL_LOGIN_SUCCESS, "/login/oauth2/code/naver", true, new AuditOrigin(OFFICE, CHROME), null));
            }
            // Someone tried the account of a member who was never there.
            save(new SecurityAuditLog(user(third), AuditAction.LOGIN_FAILURE, "/login", false, new AuditOrigin(OFFICE, FIREFOX), null));
            save(new BoardAuditLog(user(first), AuditAction.ARTICLE_CREATE, 1L, 2L, new AuditOrigin(OFFICE, CHROME), null));
            save(new BoardAuditLog(user(first), AuditAction.COMMENT_CREATE, 1L, 2L, new AuditOrigin(OFFICE, CHROME), null));
            save(new BoardAuditLog(user(first), AuditAction.COMMENT_DELETE, 1L, 2L, new AuditOrigin(OFFICE, CHROME), null));
            save(new MemberAuditLog(user(first), AuditAction.MESSAGE_SEND, new AuditOrigin(OFFICE, CHROME), null));
            save(new ServerError(500, "GET", "/ipview-broken", "java.lang.IllegalStateException", "m", null, null, OFFICE, CHROME));
            var file = Mockito.mock(ArticleAttachment.class);
            Mockito.when(file.getId()).thenReturn(988_001L);
            Mockito.when(file.getArticleId()).thenReturn(988_002L);
            Mockito.when(file.getOriginalName()).thenReturn("ipview.pdf");
            save(new AttachmentDownload(file, 988_003L, AccessType.DOWNLOAD, second.getId(), OFFICE, CHROME));
            save(new MailRequest(MailRequestKind.PASSWORD_RESET, MailRequestResult.NO_MEMBER, null, "x", OFFICE));
            save(new McpUsage(today.withDayOfMonth(1), null, OFFICE, 0L, 9));
        });
    }

    @BeforeEach
    void nothingOpened() {
        opened.clear();
    }

    @Test
    void aRobotIsNamedWithWhatItAskedForAndWhatFitsBetterThanAnIpBlock() throws Exception {
        var page = html("/admin/ip-activity/rate-limits/" + row(ROBOT), ADMIN);
        assertThat(page).satisfies(inOrder("admin-head-back\">스로틀링", "198.19.7.*", "모아 보기", "개인정보 보기", "봇 차단 →", "IP 차단 →", "로봇 (챗GPT봇)",
                "거짓일 수도", GPT_BOT.replace("+", "&#43;").substring(0, 40), "스로틀링 4번, 없는 주소 (404), 관리자 404", "로그인한 적 없음",
                "막는 중 · ", "에 풀림", "IP 차단 안 함", "봇 차단에 이름(GPTBot)을 넣는 편이 낫습니다",
                "너무 많은 요청 1번, 거절한 요청 4", "없는 주소 (404)", ">37<", "/ipview-robots2.txt", "권한 없음 (403)", "없음", "관리자 404",
                "로그인도 실패도 없음", "쓴 것 없음", "받은 것 없음", ">3번<", "/boards/ipview", ">1번<", "/marketing/7/…",
                "sudo grep '^"));
        assertThat(page).as("the address is masked, and a key in a path is not kept").doesNotContain(ROBOT, "abcdefghijkl",
                "서버 오류 (500)</td>", "메일 요청</td>", "AI 연결 (MCP)</td>");
    }

    @Test
    void aSharedAddressShowsHowManyMembersABlockWouldHitAndLinksToEachRecord() throws Exception {
        var page = html("/admin/ip-activity/rate-limits/" + row(OFFICE), ADMIN);
        assertThat(page).satisfies(inOrder("브라우저 여러 가지", "회사·학교처럼", "2명이 로그인함", "차단하면 이 회원들도", "로그인만 막음 · ",
                "로그인 실패 1번", "서버 오류 (500)", "로그인 성공 2, 로그인 실패 1", "글 1, 댓글 1, 수정·삭제 등 1", "다운로드 1", "쪽지 1",
                "비밀번호 재설정 1", "AI 연결 (MCP)", "/ipview-broken"));
        assertThat(page).doesNotContain(OFFICE, "모아보기하나", "ipview-one", "봇 차단에 이름");

        var links = LINK.matcher(page).results().map(link -> link.group(1).replace("&amp;", "&")).toList();
        assertThat(links).as("throttling, 500, security, board, downloads, members, mail").hasSize(7);
        for (var link : links) {
            assertThat(html(link, ADMIN)).as(link).contains("198.19.7.*").doesNotContain(OFFICE);
        }
        assertThat(html(links.get(2), ADMIN)).contains(">3건</p>");
    }

    @Test
    void openingTheAddressShowsItThereAndIsAuditedOnce() throws Exception {
        var row = row(ROBOT);
        var looks = "SELECT COUNT(*) FROM admin_audit_logs WHERE action = 'LOG_ADDRESS_VIEW' AND target_id = 'rate-limits:" + row + "'";
        for (int i = 0; i < 2; i++) {
            assertThat(open("rate-limits", row, ADMIN).body()).isEqualTo("{\"ip\":\"" + ROBOT + "\"}");
        }
        assertThat(jdbcTemplate.queryForObject(looks, Integer.class)).isEqualTo(1);
        assertThat(html("/admin/ip-activity/rate-limits/" + row, ADMIN)).contains(ROBOT + "</span> 모아 보기", ROBOT + "</span> ' /var/log/nginx")
                .doesNotContain("개인정보 보기");
    }

    @Test
    void onlyRecordsOfTheAdministratorsOwnMenusAreShown() throws Exception {
        var row = row(OFFICE);
        var page = html("/admin/ip-activity/rate-limits/" + row, READER);
        assertThat(page).contains("로그인 실패 1번", "보안 로그를 볼 권한이 없어 알 수 없음", "admin-read-only")
                .doesNotContain("로그인 성공 2", "/ipview-broken", "글 1", "봇 차단 →", "IP 차단 →", OFFICE);
        assertThat(html("/admin/rate-limits", READER)).contains("<h1 class=\"admin-title\">스로틀링</h1>").doesNotContain("IP 차단 →");
        assertThat(open("rate-limits", row, READER).statusCode()).as("looking whole needs MANAGE").isEqualTo(403);

        var refused = jdbcTemplate.queryForObject("SELECT MIN(id) FROM not_found_logs WHERE ip_address = ?", Long.class, ROBOT);
        assertThat(get("/admin/ip-activity/not-found/" + refused, READER).statusCode()).isEqualTo(403);
        assertThat(html("/admin/ip-activity/not-found/" + refused, ADMIN)).contains("admin-head-back\">오류 기록");
        assertThat(get("/admin/ip-activity/not-found/999999999", ADMIN).statusCode()).isEqualTo(404);
        assertThat(get("/admin/ip-activity/nope/1", ADMIN).statusCode()).as("no such record").isEqualTo(403);
    }

    private Long row(String address) {
        return jdbcTemplate.queryForObject("SELECT MAX(id) FROM rate_limit_logs WHERE ip_address = ?", Long.class, address);
    }

    private User user(User member) {
        return entityManager.getReference(User.class, member.getId());
    }

    private void save(Object entity) {
        entityManager.persist(entity);
    }

    private HttpResponse<String> open(String log, Long id, String username) throws Exception {
        return send(withCsrf(request("/api/admin/ip-activity/" + log + "/" + id + "/personal", username, PASSWORD)
                .POST(HttpRequest.BodyPublishers.noBody()), username, PASSWORD));
    }

    private HttpResponse<String> get(String path, String username) throws Exception {
        return send(request(path, username, PASSWORD).setHeader("Accept", "text/html").GET());
    }

    private String html(String path, String username) throws Exception {
        var response = get(path, username);
        assertThat(response.statusCode()).as(path + " " + response.body()).isEqualTo(200);
        return response.body();
    }
}
