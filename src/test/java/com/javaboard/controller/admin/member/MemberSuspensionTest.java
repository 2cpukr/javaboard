package com.javaboard.controller.admin.member;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.MemberSuspensionRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.member.MemberSuspensionEnd;
import com.javaboard.service.settings.ServiceTimeZone;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Blocking a member needs a reason and a chosen end; administrators see both on the member list, the audit log never
 * gets the reason, and lifting the block (by hand, by its end or by withdrawing) deletes them. Usernames start with
 * "susp-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MemberSuspensionTest extends BoardWebTest {

    private static final String ADMIN = "susp-admin";
    private static final String REASON = "광고 글 반복zq";

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private MemberSuspensionRepository suspensions;

    @Autowired
    private MemberSuspensionEnd end;

    @Autowired
    private ServiceTimeZone timeZone;

    @BeforeAll
    void seed() {
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        members(Map.of("susp-asked", "차단물음", "susp-days", "차단기간", "susp-lifted", "차단풀림", "susp-ended", "차단끝남",
                "susp-longer", "차단늘림", "susp-gone", "차단탈퇴"));
    }

    private long id(String username) {
        return Long.parseLong(userId(username));
    }

    private MemberStatus status(String username) {
        return userRepository.findById(id(username)).orElseThrow().getStatus();
    }

    private HttpResponse<String> change(String username, String body) throws Exception {
        return sendJson("PATCH", "/api/admin/members/" + id(username) + "/status", ADMIN, PASSWORD, body);
    }

    private String block(String username, String period) throws Exception {
        var response = change(username, "{\"status\":\"BLOCKED\",\"reason\":\"" + REASON + "\"," + period + "}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return response.body();
    }

    private String lastDetail(String username) {
        return jdbcTemplate.queryForList("SELECT detail FROM admin_audit_logs WHERE action = 'MEMBER_STATUS_UPDATE' "
                + "AND target_id = ? ORDER BY id DESC", String.class, userId(username)).getFirst();
    }

    private void endNow(String username) {
        jdbcTemplate.update("UPDATE member_suspensions SET expires_at = ? WHERE user_id = ?",
                Timestamp.from(Instant.now().minusSeconds(1)), id(username));
    }

    @Test
    void aReasonAndAnEndAreAskedFor() throws Exception {
        var yesterday = LocalDate.now(timeZone.zone()).minusDays(1);
        for (var refused : Map.of("{\"status\":\"BLOCKED\"}", "차단하는 이유를 입력하세요.",
                "{\"status\":\"BLOCKED\",\"reason\":\" \",\"noEnd\":true}", "차단하는 이유를 입력하세요.",
                "{\"status\":\"BLOCKED\",\"reason\":\"광고\"}", "차단 기간을 고르세요.",
                "{\"status\":\"BLOCKED\",\"reason\":\"광고\",\"noEnd\":true,\"expiresOn\":\"2099-01-01\"}", "차단 기간을 고르세요.",
                "{\"status\":\"BLOCKED\",\"reason\":\"광고\",\"expiresOn\":\"" + yesterday + "\"}", "막는 마지막 날은 오늘이나 그 뒤로 고르세요.",
                "{\"status\":\"BLOCKED\",\"reason\":\"" + "가".repeat(256) + "\",\"noEnd\":true}", "이유는 255자 이하여야 합니다.").entrySet()) {
            var response = change("susp-asked", refused.getKey());
            assertThat(response.statusCode()).as(refused.getKey()).isEqualTo(400);
            assertThat(response.body()).contains(refused.getValue());
        }
        assertThat(status("susp-asked")).isEqualTo(MemberStatus.ACTIVE);
        assertThat(suspensions.findById(id("susp-asked"))).isEmpty();
    }

    @Test
    void theListShowsWhyAndUntilWhenAndTheAuditLogOnlyUntilWhen() throws Exception {
        var today = LocalDate.now(timeZone.zone());
        var answer = JsonPath.parse(block("susp-days", "\"expiresOn\":\"" + today + "\""));
        assertThat(answer.read("$.blockReason", String.class)).isEqualTo(REASON);
        assertThat(answer.read("$.blockedUntil", String.class)).isEqualTo(today.toString());
        assertThat(end.liftEnded()).as("today is still blocked").isZero();
        assertThat(status("susp-days")).isEqualTo(MemberStatus.BLOCKED);

        var admin = browser();
        login(admin, ADMIN, PASSWORD);
        var list = page(admin, "/admin/members?q=susp-days&status=BLOCKED");
        assertThat(list).contains(">이유: " + REASON + "</div>", ">" + today.toString().substring(5) + "까지</span>");
        assertThat(lastDetail("susp-days")).isEqualTo("username=susp-admin, status=BLOCKED, until=" + today);

        block("susp-days", "\"noEnd\":true");
        assertThat(lastDetail("susp-days")).isEqualTo("username=susp-admin, status=BLOCKED, until=none");
        assertThat(page(admin, "/admin/members?q=susp-days")).contains("이유: " + REASON).doesNotContain("까지</span>");
    }

    @Test
    void liftingTheBlockForgetsTheReason() throws Exception {
        block("susp-lifted", "\"noEnd\":true");
        var answer = change("susp-lifted", "{\"status\":\"ACTIVE\"}");
        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(200);
        assertThat(JsonPath.parse(answer.body()).read("$.blockReason", String.class)).isNull();
        assertThat(status("susp-lifted")).isEqualTo(MemberStatus.ACTIVE);
        assertThat(suspensions.findById(id("susp-lifted"))).isEmpty();
        assertThat(lastDetail("susp-lifted")).isEqualTo("username=susp-admin, status=ACTIVE");

        block("susp-gone", "\"noEnd\":true");
        assertThat(sendJson("DELETE", "/api/admin/members/" + id("susp-gone"), ADMIN, PASSWORD, "{}").statusCode())
                .isEqualTo(204);
        assertThat(suspensions.findById(id("susp-gone"))).as("withdrawn").isEmpty();
    }

    @Test
    void aBlockEndsByItselfAfterItsLastDay() throws Exception {
        var later = LocalDate.now(timeZone.zone()).plusDays(7);
        block("susp-ended", "\"expiresOn\":\"" + later + "\"");
        assertThat(suspensions.findById(id("susp-ended")).orElseThrow().getExpiresAt())
                .isEqualTo(later.plusDays(1).atStartOfDay(timeZone.zone()).toInstant());
        block("susp-longer", "\"expiresOn\":\"" + later + "\"");

        endNow("susp-ended");
        assertThat(end.liftEnded()).isEqualTo(1);
        assertThat(status("susp-ended")).isEqualTo(MemberStatus.ACTIVE);
        assertThat(suspensions.findById(id("susp-ended"))).isEmpty();
        assertThat(lastDetail("susp-ended")).isEqualTo("system=true, status=ACTIVE, ended=true");
        assertThat(page(member("susp-ended"), "/my/profile")).as("signs in again").contains("차단끝남");
        assertThat(status("susp-longer")).as("not due yet").isEqualTo(MemberStatus.BLOCKED);
        assertThat(end.liftEnded()).isZero();
    }
}
