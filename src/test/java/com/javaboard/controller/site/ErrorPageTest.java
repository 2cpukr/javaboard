package com.javaboard.controller.site;

import com.javaboard.domain.security.AdminRole;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;

import java.net.http.HttpResponse;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A browser is told in plain words, with a picture, what went wrong ({@link ErrorViews}); scripts and apps still get
 * JSON. Usernames start with "errpage-".
 */
class ErrorPageTest extends WebIntegrationTest {

    private static final String PASSWORD = "Errpage!pass1";
    private static final String ADMIN_LOOK = "대시보드로";

    private static void assertPage(HttpResponse<String> answer, int status, String message) {
        assertThat(answer.statusCode()).isEqualTo(status);
        assertThat(answer.headers().firstValue("Content-Type")).hasValueSatisfying(type -> assertThat(type).startsWith("text/html"));
        assertThat(answer.body()).contains("aria-label=\"" + status + " 오류\"", message).doesNotContain("Whitelabel");
    }

    @Test
    void anAddressNoPageHasIsTheSamePageForVisitorsAndMembers() throws Exception {
        members().member("errpage-member", PASSWORD, "오류보는회원");
        var member = browser();
        loginMember(member, "errpage-member", PASSWORD);
        for (var browser : new java.net.http.HttpClient[]{browser(), member}) {
            var answer = get(browser, "/errpage-nothing");
            assertPage(answer, 404, "찾는 화면이 없습니다");
            assertThat(answer.body()).contains("홈으로").doesNotContain(ADMIN_LOOK, "errpage-nothing");
        }
        assertProblemAt(getJson(member, "/errpage-nothing"), 404, "/errpage-nothing");
    }

    @Test
    void anAdministratorWithoutTheMenuIsToldSoAndTheRefusalIsLogged() throws Exception {
        members().admin("errpage-admin", PASSWORD, AdminRole.ADMIN);
        var browser = browser();
        login(browser, "errpage-admin", PASSWORD);
        jdbcTemplate.update("DELETE FROM security_audit_logs WHERE action = 'ACCESS_DENIED'");

        var answer = get(browser, "/admin/members");
        assertPage(answer, 403, "권한이 없습니다");
        assertThat(answer.body()).contains(ADMIN_LOOK, "최고 관리자에게 메뉴 권한을 부탁하세요.", "href=\"/admin/dashboard\"");
        assertThat(lastAudit("ACCESS_DENIED")).containsEntry("PATH", "/admin/**").containsEntry("DETAIL", "INSUFFICIENT_PRIVILEGE");

        var missing = get(browser, "/admin/errpage-nothing");
        assertPage(missing, 404, "찾는 화면이 없습니다");
        assertThat(missing.body()).contains(ADMIN_LOOK);
        assertThat(get(browser, "/errpage-nothing").body()).as("outside the admin area").doesNotContain(ADMIN_LOOK);
    }

    @Test
    void visitorsAreNotShownThatThereIsAnAdminArea() throws Exception {
        assertThat(get(browser(), "/admin/errpage-nothing").body()).contains("찾는 화면이 없습니다").doesNotContain("Admin", ADMIN_LOOK);
    }

    @Test
    void aFormWhosePageIsOutOfDateIsNotCalledAMissingRight() throws Exception {
        members().member("errpage-form", PASSWORD, "오래된화면");
        var browser = browser();
        loginMember(browser, "errpage-form", PASSWORD);

        assertPage(postForm(browser, "/logout", Map.of("_csrf", "old")), 403, "화면을 새로 고친 뒤 다시 해 주세요.");
    }

    /** The other refusals have the picture with their own number and one sentence for them all. */
    @Test
    void theOtherRefusalsHaveThePageToo() throws Exception {
        members().member("errpage-other", PASSWORD, "다른오류회원");
        var browser = browser();
        loginMember(browser, "errpage-other", PASSWORD);

        assertPage(get(browser, "/boards/errpage?page=%ff"), 400, "요청을 처리하지 못했습니다");
        var token = filledIn(browser, "/my/profile", Map.of()).get("_csrf");
        assertPage(postForm(browser, "/rankings", Map.of("_csrf", token)), 405, "요청을 처리하지 못했습니다");
    }
}
