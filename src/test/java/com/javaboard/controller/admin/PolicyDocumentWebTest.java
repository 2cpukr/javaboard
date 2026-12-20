package com.javaboard.controller.admin;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.service.policy.PolicyDocuments;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static com.javaboard.support.TextOrder.inOrder;
import static com.javaboard.support.TestHtml.unversioned;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The terms of service and privacy policy: written by administrators on /admin/policies (through the policies API),
 * shown to everyone at /policies/{id} as plain text and linked from every site page's footer.
 */
class PolicyDocumentWebTest extends AdminWebTestSupport {

    private static final String API = "/api/admin/policies/";

    @Autowired
    private PolicyDocuments documents;

    @AfterEach
    void clearTexts() {
        for (var document : documents.all()) {
            restoreSetting(document.settingKey(), document.initialText());
        }
    }

    private HttpResponse<String> save(String username, String id, String content) throws IOException, InterruptedException {
        var request = request(API + id, username).header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString("{\"content\":" + json(content) + "}"));
        addCsrf(request, username);
        return send(request);
    }

    private static String json(String text) {
        var out = new StringBuilder("\"");
        for (char c : text.toCharArray()) {
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                default -> out.append(c);
            }
        }
        return out.append('"').toString();
    }

    private String page(String path) throws IOException, InterruptedException {
        return send(htmlRequest(path).GET()).body();
    }

    @Test
    void everySitePageLinksBothPoliciesFromTheFooterAndTheyStartEmpty() throws Exception {
        for (var path : new String[] {"/", "/login", "/register"}) {
            var html = page(path);
            var footer = html.substring(html.indexOf("id=\"site-footer\""));
            assertThat(footer).as(path).satisfies(inOrder("href=\"/policies/terms\"", ">이용약관<",
                    "href=\"/policies/privacy\"", ">개인정보처리방침<", "href=\"/policies/email_refusal\"", ">이메일무단수집거부<"))
                    .doesNotContain("준비 중");
        }
        var terms = send(htmlRequest("/policies/terms").GET());
        assertThat(terms.statusCode()).as("open to everyone").isEqualTo(200);
        assertThat(terms.body()).contains("<h1", "이용약관", "아직 등록되지 않았습니다.").doesNotContain("policy-updated");
        assertThat(send(htmlRequest("/policies/unknown").GET()).statusCode()).isEqualTo(404);
        assertThat(page("/policies/email_refusal")).as("a new site starts with the customary notice")
                .contains("<h1", "이메일무단수집거부", "전자우편 수집 프로그램").doesNotContain("아직 등록되지 않았습니다.");
    }

    @Test
    void anAdministratorWritesAPolicyThatEveryoneThenReadsAsPlainText() throws Exception {
        var text = "제1조 (목적)\r\n이 약관은 <b>서비스</b> 이용 조건을 정합니다.\n\n제2조 & 정의";

        var saved = save("test-admin", "terms", text);

        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        assertThat(JsonPath.<String>read(saved.body(), "$.content"))
                .isEqualTo("제1조 (목적)\n이 약관은 <b>서비스</b> 이용 조건을 정합니다.\n\n제2조 & 정의");
        assertThat(JsonPath.<String>read(saved.body(), "$.updatedAt")).as("the day only").matches("\\d{4}-\\d{2}-\\d{2}");
        assertThat(auditLogsFor("policy.terms")).singleElement()
                .satisfies(log -> assertThat(log.getAction()).isEqualTo(AuditAction.SITE_SETTING_UPDATE.name()));

        var html = page("/policies/terms");
        assertThat(html).as("the last-saved day comes after the text").satisfies(inOrder("<h1", "policy-content", "policy-updated"));
        assertThat(html).containsPattern("최종 수정 <span>\\d{4}-\\d{2}-\\d{2}</span>").contains("whitespace-pre-wrap", "policy-updated",
                "제1조 (목적)\n이 약관은 &lt;b&gt;서비스&lt;/b&gt; 이용 조건을 정합니다.\n\n제2조 &amp; 정의")
                .doesNotContain("<b>서비스</b>", "아직 등록되지 않았습니다.");
        assertThat(page("/policies/privacy")).as("the other document is untouched").contains("아직 등록되지 않았습니다.");
    }

    @Test
    void tooLongOrUnknownDocumentsAreRefusedAndMembersCannotWriteThem() throws Exception {
        var tooLong = save("test-admin", "privacy", "가".repeat(PolicyDocuments.MAX_LENGTH + 1));
        assertThat(tooLong.statusCode()).isEqualTo(400);
        assertThat(tooLong.body()).contains("30,000자");
        assertThat(save("test-admin", "privacy", "가".repeat(PolicyDocuments.MAX_LENGTH)).statusCode()).isEqualTo(200);

        assertThat(save("test-admin", "unknown", "본문").statusCode()).isEqualTo(404);
        var member = request(API + "terms", "test-member").header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString("{\"content\":\"x\"}"));
        assertThat(send(member).statusCode()).isIn(401, 403);
        assertThat(page("/policies/terms")).contains("아직 등록되지 않았습니다.");
    }

    @Test
    void theAdminScreenShowsAFormPerDocumentWithItsText() throws Exception {
        save("test-admin", "privacy", "개인정보 수집 항목: 이메일");
        var cookies = new java.net.CookieManager(null, java.net.CookiePolicy.ACCEPT_ALL);
        try (var client = java.net.http.HttpClient.newBuilder().cookieHandler(cookies).build()) {
            login(client, "test-admin");
            var html = unversioned(client.send(htmlRequest("/admin/policies").build(), HttpResponse.BodyHandlers.ofString()).body());
            assertThat(html).contains("약관·방침 관리", "/admin/policies-ui/policies.js", "data-policy-id=\"terms\"",
                    "data-policy-id=\"privacy\"", "maxlength=\"30000\"", "개인정보 수집 항목: 이메일", "아직 등록되지 않음",
                    "href=\"/policies/privacy\"");
            assertThat(html).containsPattern("aria-current=\"page\"[^>]*>|class=\"[^\"]*active[^\"]*\"[^>]*href=\"/admin/policies\"|href=\"/admin/policies\"[^>]*active");
        }
    }
}
