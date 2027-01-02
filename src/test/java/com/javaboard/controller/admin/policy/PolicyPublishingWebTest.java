package com.javaboard.controller.admin.policy;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.policy.PolicyVersion;
import com.javaboard.service.policy.PolicyDocuments;
import com.javaboard.service.policy.PolicyPublishing;
import com.javaboard.service.policy.PolicyScheduleJob;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Publishing policy documents (사용자 결정 2026-12-21): a version from a chosen day waits, with a notice on the public page,
 * until its day; the official text it replaces stays as an earlier version administrators may read or delete; a typo
 * is fixed in the official text without a new version.
 */
class PolicyPublishingWebTest extends PolicyWebTestSupport {

    @Autowired
    private PolicyScheduleJob scheduleJob;

    private void publishNow(String id, String text) throws Exception {
        assertThat(save(ADMIN, id, text).statusCode()).isEqualTo(200);
        var published = publish(id, null);
        assertThat(published.statusCode()).as(published.body()).isEqualTo(200);
    }

    private String tomorrow() {
        return LocalDate.now(serviceTimeZone.zone()).plusDays(1).toString();
    }

    @Test
    void aVersionFromALaterDayWaitsWithANoticeAndCanBeCancelled() throws Exception {
        publishNow("privacy", "첫 방침");
        save(ADMIN, "privacy", "새 방침");

        var scheduled = publish("privacy", tomorrow());

        assertThat(scheduled.statusCode()).as(scheduled.body()).isEqualTo(200);
        assertThat(JsonPath.<String>read(scheduled.body(), "$.scheduled.effectiveDay")).isEqualTo(tomorrow());
        assertThat(page("/legal/privacy")).contains("첫 방침", "policy-upcoming", tomorrow() + "</strong>부터 바뀝니다.",
                "href=\"/legal/privacy/upcoming\"").doesNotContain("새 방침");
        assertThat(page("/legal/privacy/upcoming")).contains("새 방침", "부터 시행될 문서입니다.").doesNotContain("첫 방침");
        assertThat(publish("privacy", tomorrow()).body()).as("the draft is what is scheduled").contains(PolicyPublishing.NOTHING_NEW);

        assertThat(call("DELETE", "privacy/scheduled").statusCode()).isEqualTo(200);

        assertThat(page("/legal/privacy")).contains("첫 방침").doesNotContain("policy-upcoming");
        assertThat(send(htmlRequest("/legal/privacy/upcoming").GET()).statusCode()).isEqualTo(404);
        assertThat(call("DELETE", "privacy/scheduled").statusCode()).isEqualTo(404);
        assertThat(auditLogsFor("privacy")).extracting(log -> log.getAction())
                .contains(AuditAction.POLICY_SCHEDULE_CANCEL.name());
    }

    @Test
    void onItsDayAScheduledVersionBecomesOfficialAndTheOneBeforeAnEarlierVersion() throws Exception {
        publishNow("terms", "옛 약관");
        var due = versions.save(new PolicyVersion("terms", "새 약관", Instant.now(), ADMIN));
        assertThat(page("/legal/terms")).contains("옛 약관");

        scheduleJob.promoteDue();

        assertThat(page("/legal/terms")).contains("새 약관").doesNotContain("옛 약관", "policy-upcoming");
        assertThat(versions.findById(due.getId())).hasValueSatisfying(version -> assertThat(version.scheduled()).isFalse());
        var earlier = versions.findEarlier();
        assertThat(earlier).singleElement().satisfies(version -> assertThat(version.publishedBy()).isEqualTo(ADMIN));
        var text = call("GET", "terms/versions/" + earlier.getFirst().id());
        assertThat(JsonPath.<String>read(text.body(), "$.content")).isEqualTo("옛 약관");
        assertThat(JsonPath.<Boolean>read(text.body(), "$.scheduled")).isFalse();
    }

    @Test
    void aTypoIsFixedInTheOfficialTextAloneAndTheDraftStays() throws Exception {
        assertThat(fixTypo("terms", "본문").body()).as("nothing published yet").contains(PolicyPublishing.NOTHING_PUBLISHED);
        publishNow("terms", "제1조 오타 있는 약곤\n제2조 그대로");
        var day = versions.findLive().getFirst().getEffectiveAt();
        save(ADMIN, "terms", "제1조 오타 있는 약곤\n제2조 크게 고치는 중");
        var official = call("GET", "terms/official");
        assertThat(JsonPath.<String>read(official.body(), "$.content")).as("the official text, not the draft")
                .isEqualTo("제1조 오타 있는 약곤\n제2조 그대로");
        assertThat(fixTypo("terms", "제1조 오타 있는 약곤\n제2조 그대로").body()).contains(PolicyPublishing.NO_TYPO);

        var fixed = fixTypo("terms", "제1조 오타 고친 약관\r\n제2조 그대로");

        assertThat(fixed.statusCode()).as(fixed.body()).isEqualTo(200);
        assertThat(JsonPath.<List<?>>read(fixed.body(), "$.versions")).hasSize(1);
        assertThat(JsonPath.<String>read(fixed.body(), "$.draft")).as("the draft stays as it is")
                .isEqualTo("제1조 오타 있는 약곤\n제2조 크게 고치는 중");
        assertThat(versions.findLive()).singleElement().satisfies(version -> {
            assertThat(version.getContent()).isEqualTo("제1조 오타 고친 약관\n제2조 그대로");
            assertThat(version.getEffectiveAt()).isEqualTo(day);
        });
        assertThat(versions.findEarlier()).as("the text before is not kept").isEmpty();
        assertThat(page("/legal/terms")).contains("제1조 오타 고친 약관").doesNotContain("약곤", "크게 고치는 중");
        assertThat(auditLogsFor("terms")).filteredOn(log -> log.getAction().equals(AuditAction.POLICY_TYPO_FIX.name()))
                .singleElement().satisfies(log -> assertThat(log.getDetail()).doesNotContain("약관", "약곤"));
        assertThat(fixTypo("terms", "가".repeat(PolicyDocuments.MAX_LENGTH + 1)).statusCode()).isEqualTo(400);
    }

    @Test
    void onlyEarlierVersionsCanBeDeleted() throws Exception {
        publishNow("collection", "1판");
        publishNow("collection", "2판");
        var current = versions.findLive().getFirst().getId();
        var earlier = versions.findEarlier().getFirst().id();

        assertThat(call("DELETE", "collection/versions/" + current).body()).contains(PolicyPublishing.NOT_EARLIER);
        assertThat(call("DELETE", "terms/versions/" + earlier).statusCode()).as("another document's").isEqualTo(404);
        var deleted = call("DELETE", "collection/versions/" + earlier);

        assertThat(deleted.statusCode()).as(deleted.body()).isEqualTo(200);
        assertThat(versions.findEarlier()).isEmpty();
        assertThat(page("/legal/collection")).contains("2판");
        assertThat(auditLogsFor("collection")).filteredOn(log -> log.getAction().equals(AuditAction.POLICY_VERSION_DELETE.name()))
                .singleElement().satisfies(log -> assertThat(log.getDetail()).contains("version=" + earlier));
    }

    @Test
    void anEarlierVersionOpensAsThePublicPageForAdministratorsOnly() throws Exception {
        publishNow("collection", "옛 수집 동의");
        publishNow("collection", "새 수집 동의");
        var earlier = versions.findEarlier().getFirst().id();
        var path = "/admin/policies/collection/versions/" + earlier;

        var shown = send(request(path, ADMIN, "test-password").setHeader("Accept", "text/html").GET());
        assertThat(shown.statusCode()).isEqualTo(200);
        assertThat(shown.body()).contains("policy-past", "지난 버전", "옛 수집 동의")
                .doesNotContain("새 수집 동의");
        assertThat(send(request("/admin/policies/terms/versions/" + earlier, ADMIN, "test-password")
                .setHeader("Accept", "text/html").GET()).statusCode()).as("another document's").isEqualTo(404);
        assertThat(send(htmlRequest(path).GET()).body()).as("a visitor").doesNotContain("옛 수집 동의");
        assertThat(page("/legal/collection")).contains("새 수집 동의").doesNotContain("policy-past");

        var list = send(request("/admin/policies", ADMIN, "test-password").setHeader("Accept", "text/html").GET()).body();
        assertThat(list).contains("href=\"" + path + "\"", "policy-public", "data-copy=\"/legal/collection\"");
    }
}
