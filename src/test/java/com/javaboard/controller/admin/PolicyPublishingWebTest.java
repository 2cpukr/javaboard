package com.javaboard.controller.admin;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.policy.PolicyVersion;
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
    void aTypoIsFixedInTheOfficialTextWithoutANewVersion() throws Exception {
        assertThat(call("POST", "terms/typo").body()).as("a draft first").contains(PolicyPublishing.NO_DRAFT);
        save(ADMIN, "terms", "오타 있는 약곤");
        assertThat(call("POST", "terms/typo").body()).as("nothing published yet").contains(PolicyPublishing.NOTHING_PUBLISHED);
        publish("terms", null);
        var day = versions.findLive().getFirst().getEffectiveAt();
        save(ADMIN, "terms", "오타 고친 약관");

        var fixed = call("POST", "terms/typo");

        assertThat(fixed.statusCode()).as(fixed.body()).isEqualTo(200);
        assertThat(JsonPath.<List<?>>read(fixed.body(), "$.versions")).hasSize(1);
        assertThat(versions.findLive()).singleElement().satisfies(version -> {
            assertThat(version.getContent()).isEqualTo("오타 고친 약관");
            assertThat(version.getEffectiveAt()).isEqualTo(day);
        });
        assertThat(versions.findEarlier()).as("the text before is not kept").isEmpty();
        assertThat(page("/legal/terms")).contains("오타 고친 약관").doesNotContain("약곤");
        assertThat(auditLogsFor("terms")).filteredOn(log -> log.getAction().equals(AuditAction.POLICY_TYPO_FIX.name()))
                .singleElement().satisfies(log -> assertThat(log.getDetail()).doesNotContain("약관", "약곤"));
        assertThat(call("POST", "terms/typo").body()).contains(PolicyPublishing.NOTHING_NEW);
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
}
