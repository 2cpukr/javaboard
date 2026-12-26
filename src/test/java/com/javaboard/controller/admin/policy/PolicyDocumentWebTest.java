package com.javaboard.controller.admin.policy;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.service.policy.PolicyDocuments;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static com.javaboard.support.TextOrder.inOrder;
import static com.javaboard.support.TestHtml.unversioned;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The terms of service and privacy policy: written by administrators on /admin/policies (through the policies API) as a
 * draft and published, shown to everyone at /legal/{id} as plain text and linked from every site page's footer.
 */
class PolicyDocumentWebTest extends PolicyWebTestSupport {

    @Test
    void everySitePageLinksBothPoliciesFromTheFooterAndTheyStartEmpty() throws Exception {
        for (var path : new String[] {"/", "/login", "/register"}) {
            var html = page(path);
            var footer = html.substring(html.indexOf("id=\"site-footer\""));
            assertThat(footer).as(path).satisfies(inOrder("href=\"/legal/terms\"", ">이용약관<",
                    "href=\"/legal/privacy\"", ">개인정보처리방침<", "href=\"/legal/email_refusal\"", ">이메일무단수집거부<"))
                    .doesNotContain("준비 중");
        }
        var terms = send(htmlRequest("/legal/terms").GET());
        assertThat(terms.statusCode()).as("open to everyone").isEqualTo(200);
        assertThat(terms.body()).contains("<h1", "이용약관", "아직 등록되지 않았습니다.").doesNotContain("policy-updated");
        assertThat(send(htmlRequest("/legal/unknown").GET()).statusCode()).isEqualTo(404);
        assertThat(page("/legal/email_refusal")).as("a new site starts with the customary notice")
                .contains("<h1", "이메일무단수집거부", "전자우편 수집 프로그램").doesNotContain("아직 등록되지 않았습니다.");
    }

    @Test
    void anAdministratorWritesAPolicyThatEveryoneReadsAsPlainTextOncePublished() throws Exception {
        var text = "제1조 (목적)\r\n이 약관은 <b>서비스</b> 이용 조건을 정합니다.\n\n제2조 & 정의";

        var saved = save(ADMIN, "terms", text);

        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        assertThat(JsonPath.<String>read(saved.body(), "$.draft"))
                .isEqualTo("제1조 (목적)\n이 약관은 <b>서비스</b> 이용 조건을 정합니다.\n\n제2조 & 정의");
        assertThat(JsonPath.<Boolean>read(saved.body(), "$.pending")).isTrue();
        assertThat(page("/legal/terms")).as("a draft is for administrators only").contains("아직 등록되지 않았습니다.")
                .doesNotContain("제1조");

        var published = publish("terms", null);

        assertThat(published.statusCode()).as(published.body()).isEqualTo(200);
        assertThat(JsonPath.<Boolean>read(published.body(), "$.pending")).isFalse();
        assertThat(JsonPath.<String>read(published.body(), "$.versions[0].publishedBy")).isEqualTo(ADMIN);
        assertThat(auditLogsFor("terms")).extracting(log -> log.getAction())
                .containsExactlyInAnyOrder(AuditAction.POLICY_DRAFT_SAVE.name(), AuditAction.POLICY_PUBLISH.name());
        var html = page("/legal/terms");
        assertThat(html).as("the effective day comes after the text").satisfies(inOrder("<h1", "policy-content", "policy-updated"));
        assertThat(html).containsPattern("시행일 <span>\\d{4}-\\d{2}-\\d{2}</span>").contains("whitespace-pre-wrap",
                "제1조 (목적)\n이 약관은 &lt;b&gt;서비스&lt;/b&gt; 이용 조건을 정합니다.\n\n제2조 &amp; 정의")
                .doesNotContain("<b>서비스</b>", "아직 등록되지 않았습니다.", "policy-upcoming");
        assertThat(page("/legal/privacy")).as("the other document is untouched").contains("아직 등록되지 않았습니다.");
    }

    @Test
    void tooLongOrUnknownDocumentsAreRefusedAndMembersCannotWriteThem() throws Exception {
        var tooLong = save(ADMIN, "privacy", "가".repeat(PolicyDocuments.MAX_LENGTH + 1));
        assertThat(tooLong.statusCode()).isEqualTo(400);
        assertThat(tooLong.body()).contains("30,000자");
        assertThat(save(ADMIN, "privacy", "가".repeat(PolicyDocuments.MAX_LENGTH)).statusCode()).isEqualTo(200);

        assertThat(save(ADMIN, "unknown", "본문").statusCode()).isEqualTo(404);
        var member = request(API + "terms", "test-member").header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString("{\"content\":\"x\"}"));
        assertThat(send(member).statusCode()).isIn(401, 403);
        assertThat(drafts.findById("terms")).isEmpty();
    }

    @Test
    void theAdminScreenShowsAFormPerDocumentWithItsText() throws Exception {
        save(ADMIN, "privacy", "개인정보 수집 항목: 이메일");
        var cookies = new java.net.CookieManager(null, java.net.CookiePolicy.ACCEPT_ALL);
        try (var client = java.net.http.HttpClient.newBuilder().cookieHandler(cookies).build()) {
            login(client, "test-admin");
            var html = unversioned(client.send(htmlRequest("/admin/policies").build(), HttpResponse.BodyHandlers.ofString()).body());
            assertThat(html).contains("약관·방침 관리", "/admin/policies-ui/policies.js", "data-policy-id=\"terms\"",
                    "data-policy-id=\"privacy\"", "maxlength=\"30000\"", "개인정보 수집 항목: 이메일", "아직 게시되지 않음", "게시 안 된 초안 있음")
                    .as("a document never published has no public page to link").doesNotContain("href=\"/legal/privacy\"");
            assertThat(html).containsPattern("aria-current=\"page\"[^>]*>|class=\"[^\"]*active[^\"]*\"[^>]*href=\"/admin/policies\"|href=\"/admin/policies\"[^>]*active");
        }
    }
}
