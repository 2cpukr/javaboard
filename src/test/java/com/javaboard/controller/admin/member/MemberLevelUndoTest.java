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
import com.javaboard.service.member.level.MemberLevelHistory;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Taking back the latest change of many members' levels: a bulk change and a lowered highest level, leaving alone what
 * was changed on its own since. Usernames start with "lvundo-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MemberLevelUndoTest extends WebIntegrationTest {

    private static final String PASSWORD = "Level!pass1";
    private static final String ADMIN = "lvundo-admin";
    private static final String LEVELS = "/api/admin/member-levels";
    private static final String BULK = "/api/admin/members/levels";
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

    @Autowired
    private MemberLevelHistory history;

    private long one;
    private long two;

    @BeforeAll
    void seed() {
        var admin = userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD)));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(admin, AdminRole.ADMIN)));
        one = members().member("lvundo-one", PASSWORD, "되돌림하나").getId();
        two = members().member("lvundo-two", PASSWORD, "되돌림둘").getId();
    }

    @AfterEach
    void asBefore() throws Exception {
        jdbcTemplate.update("UPDATE users SET member_level = 2, signup_pending = FALSE WHERE username LIKE 'lvundo-%'");
        jdbcTemplate.update("DELETE FROM acl_policies WHERE resource_type = 'TEST_UNDO'");
        jdbcTemplate.update("DELETE FROM marketing_campaigns WHERE title LIKE 'lvundo%'");
        siteSettings().set("block.min_level", "2");
        call("PUT", LEVELS + "/highest", "{\"highest\":10}");
        history.forgetBefore(Instant.now().plusSeconds(60));
    }

    @Test
    void aBulkChangeIsTakenBackExceptForMembersChangedSince() throws Exception {
        setLevel(one, 8);
        setLevel(two, 9);
        assertThat(changed(call("POST", BULK, "{\"from\":8,\"to\":3}"))).isEqualTo(2);
        assertThat(membersPage()).contains("레벨 8 이상 → 3</strong>, 회원 2명");
        assertThat(changed(call("POST", BULK, "{\"from\":8,\"to\":4}"))).as("changes nobody").isZero();
        long id = latest();

        assertThat(call("PATCH", "/api/admin/members/" + two + "/level", "{\"level\":5}").statusCode()).isEqualTo(200);
        assertThat(call("PATCH", "/api/admin/members/" + two + "/level", "{\"level\":3}").statusCode()).isEqualTo(200);
        var preview = call("GET", BULK + "/undo/" + id, "");
        assertThat(preview.statusCode()).as(preview.body()).isEqualTo(200);
        assertThat(JsonPath.<Integer>read(preview.body(), "$.members")).isEqualTo(1);
        assertThat(JsonPath.<List<String>>read(preview.body(), "$.left")).containsExactly("회원 1명");

        var undone = call("POST", BULK + "/undo/" + id, "");
        assertThat(undone.statusCode()).as(undone.body()).isEqualTo(204);
        assertThat(level(one)).isEqualTo(8);
        assertThat(level(two)).as("changed on its own since").isEqualTo(3);
        assertThat(lastAudit("MEMBER_LEVEL_BULK_UNDO")).containsEntry("target_id", "8")
                .containsEntry("detail", "username=lvundo-admin, from=3,to=8,count=1,left=1");
        assertThat(call("POST", BULK + "/undo/" + id, "").statusCode()).as("only once").isEqualTo(409);
        assertThat(membersPage()).doesNotContain("level-undo-open");
    }

    @Test
    void onlyTheLatestChangeCanBeTakenBackAndOnlyForThirtyDays() throws Exception {
        setLevel(one, 9);
        call("POST", BULK, "{\"from\":9,\"to\":7}");
        long first = latest();
        call("POST", BULK, "{\"from\":7,\"to\":4}");
        assertThat(call("POST", BULK + "/undo/" + first, "").statusCode()).isEqualTo(409);
        assertThat(level(one)).isEqualTo(4);
        assertThat(call("POST", LEVELS + "/highest/undo/" + latest(), "").statusCode()).as("not a lowering").isEqualTo(409);

        history.run();
        assertThat(membersPage()).contains("level-undo-open");
        jdbcTemplate.update("UPDATE member_level_changes SET created_at = ?", Timestamp.from(Instant.now().minus(Duration.ofDays(31))));
        history.run();
        assertThat(count("member_level_changes")).isZero();
        assertThat(count("member_levels_before")).isZero();
    }

    @Test
    void aMemberWaitingForAnEmailWaitsAgainUnlessTheyVerifiedItSince() throws Exception {
        jdbcTemplate.update("UPDATE users SET member_level = 1, signup_pending = TRUE WHERE id IN (?, ?)", one, two);
        jdbcTemplate.update("UPDATE user_profiles SET email_verified = FALSE WHERE user_id IN (?, ?)", one, two);
        call("POST", BULK, "{\"from\":1,\"to\":6}");
        assertThat(pending(one)).isFalse();
        jdbcTemplate.update("UPDATE user_profiles SET email_verified = TRUE WHERE user_id = ?", two);

        assertThat(call("POST", BULK + "/undo/" + latest(), "").statusCode()).isEqualTo(204);
        assertThat(level(one)).isEqualTo(1);
        assertThat(pending(one)).isTrue();
        assertThat(level(two)).as("verified, so nothing to wait for").isEqualTo(2);
        assertThat(pending(two)).isFalse();
    }

    @Test
    void aLoweredHighestLevelComesBackWithEverythingItMoved() throws Exception {
        String icon = JsonPath.read(uploadFile(LEVELS + "/icons", ADMIN, PASSWORD, "icon.png", "image/png", PNG).body(), "$.iconFile");
        call("PUT", LEVELS + "/9", "{\"name\":\"우수\",\"iconFile\":\"" + icon + "\"}");
        setLevel(one, 9);
        setLevel(two, 10);
        rule("x", AclPermission.READ, "9", AclEffect.ALLOW);
        rule("x", AclPermission.WRITE, "10", AclEffect.DENY);
        rule("x", AclPermission.WRITE, "7", AclEffect.ALLOW);
        rule("y", AclPermission.READ, "10", AclEffect.ALLOW);
        siteSettings().set("block.min_level", "10");
        long kept = mailing("lvundo 그대로");
        long changed = mailing("lvundo 바뀜");
        var rules = rules("x");

        var lowered = call("PUT", LEVELS + "/highest", "{\"highest\":8,\"moves\":{\"member:9\":7,\"member:10\":8,"
                + "\"rule:TEST_UNDO:x:9\":7,\"rule:TEST_UNDO:x:10\":7,\"rule:TEST_UNDO:y:10\":8,\"setting:block.min_level\":6,"
                + "\"mailing:" + kept + "\":5,\"mailing:" + changed + "\":5}}");
        assertThat(lowered.statusCode()).as(lowered.body()).isEqualTo(200);
        assertThat(rules("x")).isNotEqualTo(rules);
        assertThat(send(request("/level-icons/" + icon)).statusCode()).as("kept while it can be undone").isEqualTo(200);
        assertThat(page("/admin/member-levels")).contains("최고 레벨 10 → 8</strong>, 회원 2명 옮김");

        jdbcTemplate.update("UPDATE marketing_campaigns SET min_level = 3 WHERE id = ?", changed);
        rule("y", AclPermission.WRITE, "3", AclEffect.ALLOW);
        var preview = call("GET", LEVELS + "/highest/undo/" + latest(), "");
        assertThat(JsonPath.<Integer>read(preview.body(), "$.highestAfter")).isEqualTo(10);
        assertThat(JsonPath.<List<String>>read(preview.body(), "$.restored")).hasSize(5)
                .contains("레벨 9, 10의 이름과 아이콘", "회원 2명의 원래 레벨").anyMatch(line -> line.contains("lvundo 그대로"));
        assertThat(JsonPath.<List<String>>read(preview.body(), "$.left")).hasSize(2).anyMatch(line -> line.contains("lvundo 바뀜"));

        var undone = call("POST", LEVELS + "/highest/undo/" + latest(), "");
        assertThat(undone.statusCode()).as(undone.body()).isEqualTo(204);
        assertThat(levels.list()).hasSize(10);
        assertThat(levels.list().get(8).name()).isEqualTo("우수");
        assertThat(levels.list().get(8).iconFile()).isEqualTo(icon);
        assertThat(send(request("/level-icons/" + icon)).statusCode()).isEqualTo(200);
        assertThat(level(one)).isEqualTo(9);
        assertThat(level(two)).isEqualTo(10);
        assertThat(rules("x")).isEqualTo(rules);
        assertThat(rules("y")).as("changed since").containsExactlyInAnyOrder("8:READ:ALLOW", "3:WRITE:ALLOW");
        assertThat(jdbcTemplate.queryForObject("SELECT setting_value FROM site_settings WHERE setting_key = 'block.min_level'",
                String.class)).isEqualTo("10");
        assertThat(minLevel(kept)).isEqualTo(9);
        assertThat(minLevel(changed)).isEqualTo(3);
        assertThat(lastAudit("LEVEL_HIGHEST_UNDO")).containsEntry("detail",
                "username=lvundo-admin, from=8,to=10,count=2,left=0,others=3");
        call("PUT", LEVELS + "/9", "{\"name\":\"레벨 9\"}");
    }

    @Test
    void aLevelAddedAgainWithANewNameKeepsIt() throws Exception {
        String icon = JsonPath.read(uploadFile(LEVELS + "/icons", ADMIN, PASSWORD, "icon.png", "image/png", PNG).body(), "$.iconFile");
        call("PUT", LEVELS + "/9", "{\"name\":\"예전\",\"iconFile\":\"" + icon + "\"}");
        call("PUT", LEVELS + "/10", "{\"name\":\"으뜸\"}");
        call("PUT", LEVELS + "/highest", "{\"highest\":8}");
        call("PUT", LEVELS + "/highest", "{\"highest\":9}");
        call("PUT", LEVELS + "/9", "{\"name\":\"새 이름\"}");

        assertThat(call("POST", LEVELS + "/highest/undo/" + latest(), "").statusCode()).isEqualTo(204);
        assertThat(levels.list().subList(8, 10)).extracting(MemberLevelView::name).containsExactly("새 이름", "으뜸");
        assertThat(send(request("/level-icons/" + icon)).statusCode()).as("its level did not come back").isEqualTo(404);
        call("PUT", LEVELS + "/9", "{\"name\":\"레벨 9\"}");
        call("PUT", LEVELS + "/10", "{\"name\":\"레벨 10\"}");
    }

    @Test
    void takingALoweringBackNeedsTheMenusItChanges() throws Exception {
        var user = userRepository.save(new User("lvundo-levels", passwordEncoder.encode(PASSWORD)));
        var levelsOnly = adminUserRepository.save(new AdminUser(user, AdminRole.ADMIN));
        for (var permission : List.of(AclPermission.READ, AclPermission.MANAGE)) {
            aclPolicyRepository.save(AclPolicy.allow("ADMIN_MENU", "member-levels", permission, AclSubjectType.ADMIN,
                    String.valueOf(levelsOnly.getId())));
        }
        setLevel(one, 9);
        call("PUT", LEVELS + "/highest", "{\"highest\":8,\"moves\":{\"member:9\":3}}");
        assertThat(sendJson("POST", LEVELS + "/highest/undo/" + latest(), "lvundo-levels", PASSWORD, "").statusCode()).isEqualTo(403);
        assertThat(sendJson("POST", BULK + "/undo/" + latest(), "lvundo-levels", PASSWORD, "").statusCode()).isEqualTo(403);
        assertThat(level(one)).isEqualTo(3);
        assertThat(levels.list()).as("nothing was undone").hasSize(8);
    }

    @Test
    void aPurgedMemberLeavesNoOldLevelBehind() throws Exception {
        long gone = members().member("lvundo-gone", PASSWORD, "되돌림파기").getId();
        setLevel(gone, 9);
        call("POST", BULK, "{\"from\":9,\"to\":4}");
        assertThat(count("member_levels_before")).isEqualTo(1);
        jdbcTemplate.update("UPDATE users SET status = 'WITHDRAWN' WHERE id = ?", gone);
        assertThat(call("POST", "/api/admin/withdrawn-members/" + gone + "/purge", "{\"username\":\"lvundo-gone\"}").statusCode()).isBetween(200, 204);
        assertThat(count("member_levels_before")).isZero();
        assertThat(call("POST", BULK + "/undo/" + latest(), "").statusCode()).isEqualTo(204);
    }

    private java.net.http.HttpResponse<String> call(String method, String path, String body) throws Exception {
        return sendJson(method, path, ADMIN, PASSWORD, body);
    }

    private static int changed(java.net.http.HttpResponse<String> answer) {
        return JsonPath.read(answer.body(), "$.changed");
    }

    private String membersPage() throws Exception {
        return page("/admin/members");
    }

    private String page(String path) throws Exception {
        return send(request(path, ADMIN, PASSWORD).setHeader("Accept", "text/html")).body();
    }

    private long latest() {
        return jdbcTemplate.queryForObject("SELECT id FROM member_level_changes", Long.class);
    }

    private int count(String table) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }

    private void setLevel(long user, int level) {
        jdbcTemplate.update("UPDATE users SET member_level = ? WHERE id = ?", level, user);
    }

    private int level(long user) {
        return jdbcTemplate.queryForObject("SELECT member_level FROM users WHERE id = ?", Integer.class, user);
    }

    private boolean pending(long user) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("SELECT signup_pending FROM users WHERE id = ?", Boolean.class, user));
    }

    private void rule(String key, AclPermission action, String level, AclEffect effect) {
        aclPolicyRepository.save(new AclPolicy("TEST_UNDO", key, action, AclSubjectType.LEVEL, level, effect, null));
    }

    private List<String> rules(String key) {
        return aclPolicyRepository.findByResourceTypeAndResourceKey("TEST_UNDO", key).stream()
                .map(rule -> rule.getSubjectKey() + ":" + rule.getAction() + ":" + rule.getEffect()).sorted().toList();
    }

    private long mailing(String title) {
        return campaigns.save(MarketingCampaign.notice(MarketingChannel.NOTIFICATION, MarketingAudience.LEVEL, 9, null,
                title, "본문", "{}", Instant.now().plusSeconds(86_400), null, "lvundo-key")).getId();
    }

    private int minLevel(long mailing) {
        return jdbcTemplate.queryForObject("SELECT min_level FROM marketing_campaigns WHERE id = ?", Integer.class, mailing);
    }
}
