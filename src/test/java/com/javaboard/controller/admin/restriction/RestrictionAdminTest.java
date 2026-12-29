package com.javaboard.controller.admin.restriction;

import com.javaboard.domain.security.AdminRole;
import com.javaboard.service.restriction.SiteRestrictions;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpResponse;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The 이용 제한 screen: only super administrators, its checks, its audit rows and the end that opens everything by itself. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RestrictionAdminTest extends WebIntegrationTest {

    private static final String PASSWORD = "Restrict!pass1";
    private static final String[] KEYS = {SiteRestrictions.SIGNUP_CLOSED_KEY, SiteRestrictions.READ_ONLY_KEY,
            SiteRestrictions.SIGN_IN_CLOSED_KEY, SiteRestrictions.NOTICE_KEY, SiteRestrictions.ENDS_AT_KEY,
            SiteRestrictions.OPENS_ITSELF_KEY};

    @Autowired
    private SiteRestrictions restrictions;

    @BeforeAll
    void seed() {
        members().admin("rst-super", PASSWORD, AdminRole.SUPER_ADMIN);
        menuAdmin("rst-admin", PASSWORD);
    }

    @AfterEach
    void open() {
        siteSettings().restore();
    }

    /** Saves the screen with the named switches on. */
    private HttpResponse<String> save(String username, List<String> on, String notice, String endsAt, boolean opensItself)
            throws Exception {
        siteSettings().keep(KEYS);
        return sendJson("PUT", "/api/admin/restrictions", username, PASSWORD, """
                {"signupClosed":%s,"readOnly":%s,"memberSignInClosed":%s,"notice":"%s","endsAt":"%s","opensItself":%s}"""
                .formatted(on.contains("signupClosed"), on.contains("readOnly"), on.contains("memberSignInClosed"), notice, endsAt, opensItself));
    }

    private static String in(int days) {
        return LocalDateTime.now(ZoneId.of("Asia/Seoul")).plusDays(days).truncatedTo(ChronoUnit.MINUTES).toString();
    }

    @Test
    void onlySuperAdministratorsSeeAndChangeIt() throws Exception {
        var admin = browser();
        login(admin, "rst-admin", PASSWORD);
        assertThat(get(admin, "/admin/restrictions").statusCode()).isEqualTo(403);
        assertThat(save("rst-admin", List.of("readOnly"), "", "", false).statusCode()).isEqualTo(403);
        assertThat(restrictions.readOnly()).isFalse();
    }

    @Test
    void eachSwitchIsSavedByItselfAndAuditedByKeyWithoutTheNotice() throws Exception {
        assertThat(save("rst-super", List.of("signupClosed", "readOnly"), "이사하는 중", in(3), false).statusCode()).isEqualTo(204);
        assertThat(restrictions.signupClosed()).isTrue();
        assertThat(restrictions.readOnly()).isTrue();
        assertThat(restrictions.memberSignInClosed()).isFalse();
        assertThat(restrictions.reason()).startsWith("이사하는 중 ").endsWith("까지 (예정)");
        var superAdmin = browser();
        login(superAdmin, "rst-super", PASSWORD);
        assertThat(get(superAdmin, "/admin/restrictions").body()).contains("가입 중단, 읽기 전용 켜짐", "이사하는 중</textarea>",
                "value=\"" + in(3).substring(0, 10));
        var audits = jdbcTemplate.queryForList("SELECT target_id, detail FROM admin_audit_logs WHERE action = 'SITE_SETTING_UPDATE' "
                + "AND target_id LIKE 'restriction.%'");
        assertThat(audits).extracting(row -> row.get("TARGET_ID")).contains(SiteRestrictions.SIGNUP_CLOSED_KEY, SiteRestrictions.READ_ONLY_KEY,
                SiteRestrictions.NOTICE_KEY).doesNotContain(SiteRestrictions.SIGN_IN_CLOSED_KEY);
        assertThat(audits.toString()).doesNotContain("이사하는 중");
    }

    @Test
    void anEndThatOpensMustBeSetAndStillToCome() throws Exception {
        assertThat(save("rst-super", List.of("readOnly"), "", "", true).body()).contains("저절로 풀려면");
        assertThat(save("rst-super", List.of("readOnly"), "", in(-1), true).body()).contains("이미 지난 때");
        assertThat(save("rst-super", List.of("readOnly"), "", "다음 주", false).statusCode()).isEqualTo(400);
        assertThat(save("rst-super", List.of("readOnly"), "가".repeat(301), "", false).body()).contains("300자까지");
        assertThat(restrictions.readOnly()).as("nothing of a refused save is kept").isFalse();
    }

    @Test
    void everythingOpensAtTheEndOnlyWhenAskedTo() throws Exception {
        assertThat(save("rst-super", List.of("readOnly", "memberSignInClosed"), "안내", in(-1), false).statusCode()).isEqualTo(204);
        assertThat(restrictions.readOnly()).as("the end only informs").isTrue();
        assertThat(restrictions.reason()).as("an end that passed is not told").isEqualTo("안내");
        assertThat(restrictions.signupClosed()).as("a new member could not sign in").isTrue();

        siteSettings().set(SiteRestrictions.OPENS_ITSELF_KEY, true);
        assertThat(restrictions.readOnly()).isFalse();
        assertThat(restrictions.memberSignInClosed()).isFalse();
        assertThat(restrictions.signupClosed()).isFalse();
        var superAdmin = browser();
        login(superAdmin, "rst-super", PASSWORD);
        assertThat(get(superAdmin, "/admin/restrictions").body()).doesNotContain("id=\"restrictions-on\"");
    }
}
