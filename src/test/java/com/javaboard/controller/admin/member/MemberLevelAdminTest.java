package com.javaboard.controller.admin.member;

import com.javaboard.domain.marketing.MarketingAudience;
import com.javaboard.domain.marketing.MarketingCampaign;
import com.javaboard.domain.member.MarketingChannel;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclEffect;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.dto.member.level.MemberLevelView;
import com.javaboard.repository.marketing.MarketingCampaignRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.member.level.MemberLevelAdminService;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The admin "회원 레벨" page and the level tools of member management: names and icons, the highest level (lowered
 * only once nothing uses the levels above), one member's level and the bulk change. Usernames start with "lvadm-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MemberLevelAdminTest extends WebIntegrationTest {

    private static final String PASSWORD = "Level!pass1";
    private static final String ADMIN = "lvadm-admin";
    private static final String LEVELS = "/api/admin/member-levels";
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13, 'I', 'H', 'D', 'R'};

    @Autowired
    private MemberLevelAdminService levels;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private MarketingCampaignRepository campaigns;

    private long member;
    private long adminUser;

    @BeforeAll
    void seed() {
        var admin = userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD)));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(admin, AdminRole.ADMIN)));
        adminUser = admin.getId();
        member = userRepository.save(new User("lvadm-member", passwordEncoder.encode(PASSWORD))).getId();
    }

    @AfterEach
    void tenLevels() throws Exception {
        jdbcTemplate.update("UPDATE users SET member_level = 2 WHERE username LIKE 'lvadm-%'");
        jdbcTemplate.update("DELETE FROM acl_policies WHERE subject_type = 'LEVEL' AND resource_type = 'TEST_LEVEL'");
        jdbcTemplate.update("DELETE FROM marketing_campaigns WHERE title LIKE 'lvadm%'");
        call("PUT", LEVELS + "/highest", "{\"highest\":10}");
    }

    private java.net.http.HttpResponse<String> call(String method, String path, String body) throws Exception {
        return sendJson(method, path, ADMIN, PASSWORD, body);
    }

    @Test
    void levelsStartAtTenAndTakeANameAndAnIcon() throws Exception {
        assertThat(levels.list()).extracting(MemberLevelView::name).hasSize(10).startsWith("비회원", "레벨 2")
                .endsWith("레벨 10");

        assertThat(uploadFile(LEVELS + "/icons", ADMIN, PASSWORD, "x.svg", "image/svg+xml",
                "<svg xmlns=\"http://www.w3.org/2000/svg\"/>".getBytes(StandardCharsets.UTF_8)).statusCode()).isEqualTo(400);
        var uploaded = uploadFile(LEVELS + "/icons", ADMIN, PASSWORD, "icon.png", "image/png", PNG);
        assertThat(uploaded.statusCode()).as(uploaded.body()).isEqualTo(201);
        String icon = JsonPath.read(uploaded.body(), "$.iconFile");

        var saved = call("PUT", LEVELS + "/3", "{\"name\":\" 새싹 \",\"iconFile\":\"" + icon + "\"}");
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        assertThat(JsonPath.<String>read(saved.body(), "$.name")).isEqualTo("새싹");
        assertThat(JsonPath.<String>read(saved.body(), "$.iconUrl")).isEqualTo("/level-icons/" + icon);
        assertThat(lastAudit("LEVEL_UPDATE")).containsEntry("target_id", "3").containsEntry("detail", "username=lvadm-admin, changed=name,icon");
        var served = send(request("/level-icons/" + icon));
        assertThat(served.statusCode()).isEqualTo(200);
        assertThat(served.headers().firstValue("Content-Type")).hasValue("image/png");

        assertThat(call("PUT", LEVELS + "/3", "{\"name\":\"레벨 3\",\"iconFile\":null}").statusCode()).isEqualTo(200);
        assertThat(send(request("/level-icons/" + icon)).statusCode()).as("the replaced icon is removed").isEqualTo(404);
        assertThat(call("PUT", LEVELS + "/3", "{\"name\":\" \"}").statusCode()).isEqualTo(400);
    }

    @Test
    void theMembersOwnCardShowsTheLevelInShortOrItsNameOrIcon() throws Exception {
        var client = browser();
        loginMember(client, "lvadm-member", PASSWORD);
        assertThat(levelOnTheCard(client)).contains("data-level=\"2\"", "title=\"레벨 2\"",
                "aria-hidden=\"true\">Lv 2</span><span class=\"sr-only\">레벨 2</span>");
        try {
            assertThat(call("PUT", LEVELS + "/2", "{\"name\":\"정회원\",\"iconFile\":null}").statusCode()).isEqualTo(200);
            assertThat(levelOnTheCard(client)).contains("title=\"정회원\"", "aria-hidden=\"true\">정회원</span>")
                    .doesNotContain("Lv", "레벨");

            String icon = JsonPath.read(uploadFile(LEVELS + "/icons", ADMIN, PASSWORD, "icon.png", "image/png", PNG).body(), "$.iconFile");
            assertThat(call("PUT", LEVELS + "/2", "{\"name\":\"정회원\",\"iconFile\":\"" + icon + "\"}").statusCode()).isEqualTo(200);
            assertThat(levelOnTheCard(client)).contains("src=\"/level-icons/" + icon + "\"", "alt=\"정회원\"").doesNotContain(">정회원<");
        } finally {
            call("PUT", LEVELS + "/2", "{\"name\":\"레벨 2\",\"iconFile\":null}");
        }
    }

    /** The part of the sidebar's profile card in front of the nickname. */
    private String levelOnTheCard(java.net.http.HttpClient client) throws Exception {
        var html = get(client, "/").body();
        return html.substring(html.indexOf("id=\"profile-card\""), html.indexOf("profile-nickname"));
    }

    @Test
    void loweringNeedsALevelForEverythingAboveIt() throws Exception {
        var changed = call("PATCH", "/api/admin/members/" + member + "/level", "{\"level\":9}");
        assertThat(changed.statusCode()).as(changed.body()).isEqualTo(200);
        assertThat(JsonPath.<Integer>read(changed.body(), "$.level")).isEqualTo(9);
        assertThat(lastAudit("MEMBER_LEVEL_UPDATE")).containsEntry("detail", "username=lvadm-admin, from=2,to=9");
        aclPolicyRepository.save(AclPolicy.allow("TEST_LEVEL", "x", AclPermission.READ, AclSubjectType.LEVEL, "10"));

        var refused = call("PUT", LEVELS + "/highest", "{\"highest\":8}");
        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(refused.body()).contains("옮길 레벨을 고르세요", "레벨 9 회원 1명", "x TEST_LEVEL · 읽기");

        jdbcTemplate.update("DELETE FROM acl_policies WHERE resource_type = 'TEST_LEVEL'");
        // How many it would change is asked first.
        assertThat(JsonPath.<Integer>read(call("GET", "/api/admin/members/levels?from=9&to=3", "").body(), "$.changed")).isEqualTo(1);
        assertThat(JsonPath.<Integer>read(call("GET", "/api/admin/members/levels?from=9&to=9", "").body(), "$.changed")).isZero();
        var bulk = call("POST", "/api/admin/members/levels", "{\"from\":9,\"to\":3}");
        assertThat(bulk.statusCode()).as(bulk.body()).isEqualTo(200);
        assertThat(JsonPath.<Integer>read(bulk.body(), "$.changed")).isEqualTo(1);
        assertThat(lastAudit("MEMBER_LEVEL_BULK_UPDATE")).containsEntry("detail", "username=lvadm-admin, from=9,to=3,count=1");

        var lowered = call("PUT", LEVELS + "/highest", "{\"highest\":8}");
        assertThat(lowered.statusCode()).as(lowered.body()).isEqualTo(200);
        assertThat(JsonPath.<List<Integer>>read(lowered.body(), "$[*].level")).hasSize(8);
        assertThat(lastAudit("LEVEL_HIGHEST_UPDATE")).containsEntry("detail", "username=lvadm-admin, from=10,to=8");
        assertThat(call("PATCH", "/api/admin/members/" + member + "/level", "{\"level\":9}").statusCode()).isEqualTo(400);
        assertThat(call("PUT", LEVELS + "/highest", "{\"highest\":1}").statusCode()).isEqualTo(400);

        assertThat(send(request("/admin/members?level=3", ADMIN, PASSWORD).setHeader("Accept", "text/html")).body()).contains("data-id=\"" + member + "\"");
        assertThat(send(request("/admin/members?level=4", ADMIN, PASSWORD).setHeader("Accept", "text/html")).body()).doesNotContain("data-id=\"" + member + "\"");
    }

    @Test
    void loweringMovesEachUseToItsOwnLevel() throws Exception {
        jdbcTemplate.update("UPDATE users SET member_level = 9 WHERE id = ?", member);
        long other = userRepository.save(new User("lvadm-other", passwordEncoder.encode(PASSWORD))).getId();
        jdbcTemplate.update("UPDATE users SET member_level = 10, status = 'WITHDRAWN' WHERE id = ?", other);
        rule(AclPermission.READ, "9", AclEffect.ALLOW);
        rule(AclPermission.WRITE, "9", AclEffect.ALLOW);
        rule(AclPermission.WRITE, "10", AclEffect.DENY);
        rule(AclPermission.WRITE, "7", AclEffect.ALLOW);
        siteSettings().set("block.min_level", "10");
        long notice = mailing("lvadm 예약", "SCHEDULED");

        var uses = call("GET", LEVELS + "/highest/8/uses", "");
        assertThat(uses.statusCode()).as(uses.body()).isEqualTo(200);
        assertThat(JsonPath.<List<String>>read(uses.body(), "$[*].key")).containsExactlyInAnyOrder("member:9", "member:10",
                "rule:TEST_LEVEL:x:9", "rule:TEST_LEVEL:x:10", "setting:block.min_level", "mailing:" + notice);
        assertThat(uses.body()).contains("탈퇴 회원 1명 포함", "읽기, 글쓰기", "예약된 공지 “lvadm 예약”");

        var moves = "\"rule:TEST_LEVEL:x:9\":7,\"rule:TEST_LEVEL:x:10\":7,\"setting:block.min_level\":6,\"mailing:" + notice + "\":5";
        assertThat(lower(8, "\"member:9\":7,\"member:10\":9," + moves).statusCode()).as("9 goes away too").isEqualTo(400);
        assertThat(lower(8, "\"member:9\":7," + moves).statusCode()).as("nothing picked for level 10").isEqualTo(409);
        assertThat(level(member)).as("a refused change moves nothing").isEqualTo(9);

        var lowered = lower(8, "\"member:9\":7,\"member:10\":8," + moves);
        assertThat(lowered.statusCode()).as(lowered.body()).isEqualTo(200);
        assertThat(level(member)).isEqualTo(7);
        assertThat(level(other)).isEqualTo(8);
        assertThat(aclPolicyRepository.findByResourceTypeAndResourceKey("TEST_LEVEL", "x"))
                .extracting(rule -> rule.getSubjectKey() + ":" + rule.getAction() + ":" + rule.getEffect())
                .as("rules that meet become one, and DENY stays").containsExactlyInAnyOrder("7:READ:ALLOW", "7:WRITE:DENY");
        assertThat(jdbcTemplate.queryForObject("SELECT setting_value FROM site_settings WHERE setting_key = 'block.min_level'",
                String.class)).isEqualTo("6");
        assertThat(jdbcTemplate.queryForObject("SELECT min_level FROM marketing_campaigns WHERE id = ?", Integer.class, notice))
                .isEqualTo(5);
        assertThat(lastAudit("LEVEL_HIGHEST_UPDATE").get("detail").toString())
                .contains("from=10,to=8,moves=", "member:9@9>7", "mailing:" + notice + "@9>5");
    }

    @Test
    void aMailingBeingSentHoldsTheLevel() throws Exception {
        mailing("lvadm 발송 중", "SENDING");
        var refused = call("GET", LEVELS + "/highest/8/uses", "");
        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(refused.body()).contains("보내는 중인 발송", "lvadm 발송 중");
        assertThat(call("GET", LEVELS + "/highest/9/uses", "").body()).isEqualTo("[]");
    }

    @Test
    void theLevelScreenGivesNoWayAroundOtherMenusPermissions() throws Exception {
        var user = userRepository.save(new User("lvadm-levels", passwordEncoder.encode(PASSWORD)));
        var levelsOnly = adminUserRepository.save(new AdminUser(user, AdminRole.ADMIN));
        for (var permission : List.of(AclPermission.READ, AclPermission.MANAGE)) {
            aclPolicyRepository.save(AclPolicy.allow("ADMIN_MENU", "member-levels", permission, AclSubjectType.ADMIN,
                    String.valueOf(levelsOnly.getId())));
        }
        jdbcTemplate.update("UPDATE users SET member_level = 9 WHERE id = ?", member);
        var refused = sendJson("PUT", LEVELS + "/highest", "lvadm-levels", PASSWORD, "{\"highest\":8,\"moves\":{\"member:9\":3}}");
        assertThat(refused.statusCode()).as(refused.body()).isEqualTo(403);
        assertThat(level(member)).isEqualTo(9);
    }

    private java.net.http.HttpResponse<String> lower(int highest, String moves) throws Exception {
        return call("PUT", LEVELS + "/highest", "{\"highest\":" + highest + ",\"moves\":{" + moves + "}}");
    }

    private void rule(AclPermission action, String level, AclEffect effect) {
        aclPolicyRepository.save(new AclPolicy("TEST_LEVEL", "x", action, AclSubjectType.LEVEL, level, effect, null));
    }

    private int level(long user) {
        return jdbcTemplate.queryForObject("SELECT member_level FROM users WHERE id = ?", Integer.class, user);
    }

    private long mailing(String title, String status) {
        var saved = campaigns.save(MarketingCampaign.notice(MarketingChannel.NOTIFICATION, MarketingAudience.LEVEL, 9, null,
                title, "본문", "{}", java.time.Instant.now().plusSeconds(86_400), null, "lvadm-key"));
        jdbcTemplate.update("UPDATE marketing_campaigns SET status = ? WHERE id = ?", status, saved.getId());
        return saved.getId();
    }

    @Test
    void administratorAccountsKeepTheHighestLevel() throws Exception {
        assertThat(call("PATCH", "/api/admin/members/" + adminUser + "/level", "{\"level\":3}").statusCode()).isEqualTo(404);
        jdbcTemplate.update("UPDATE users SET member_level = 9 WHERE username LIKE 'lvadm-%'");
        call("POST", "/api/admin/members/levels", "{\"from\":9,\"to\":4}");
        assertThat(jdbcTemplate.queryForObject("SELECT member_level FROM users WHERE id = ?", Integer.class, adminUser))
                .isEqualTo(9);
        assertThat(jdbcTemplate.queryForObject("SELECT member_level FROM users WHERE id = ?", Integer.class, member))
                .isEqualTo(4);
    }
}
