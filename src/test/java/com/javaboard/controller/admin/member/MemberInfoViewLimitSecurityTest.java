package com.javaboard.controller.admin.member;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.member.MemberInfoViewLimit;
import com.javaboard.service.member.PersonalViewPace;
import com.javaboard.support.InParallel;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Security: a stolen administrator account cannot read every member's email and IP one after another. One
 * administrator sees 30 members within an hour and 240 within a day ({@link MemberInfoViewLimit}), super administrators
 * too; going over refuses only that and raises an alert naming the account. Usernames start with "infolimit-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MemberInfoViewLimitSecurityTest extends WebIntegrationTest {

    private static final String PASSWORD = "InfoLimit!pass1";
    private static final String MEMBERS = "/api/admin/members/";
    private static final String WITHDRAWN = "/api/admin/withdrawn-members/";

    @Autowired private UserRepository users;
    @Autowired private AdminUserRepository admins;
    @Autowired private PasswordEncoder encoder;
    @Autowired private StorageTimeZone storageTimeZone;

    private List<Long> members;
    private Long withdrawn;

    @BeforeAll
    void seed() {
        members = users.saveAll(IntStream.range(0, 34).mapToObj(n -> new User("infolimit-member-" + n, "x")).toList())
                .stream().map(User::getId).toList();
        var left = new User("infolimit-left", "x");
        left.setStatus(MemberStatus.WITHDRAWN);
        withdrawn = users.save(left).getId();
    }

    @Test
    void theThirtyFirstMemberInAnHourIsRefusedAndAlerted() throws Exception {
        var admin = admin("infolimit-hour", AdminRole.ADMIN);
        seen(admin, 1, 29, Duration.ofMinutes(30));
        assertThat(status(WITHDRAWN, withdrawn, "infolimit-hour")).as("the 30th, a withdrawn member").isEqualTo(200);
        assertThat(alerts(admin)).isEmpty();

        var refused = view(MEMBERS, members.get(0), "infolimit-hour");
        assertThat(refused.statusCode()).isEqualTo(429);
        assertThat(JsonPath.parse(refused.body()).read("$.detail", String.class))
                .startsWith("회원 정보는 관리자마다 1시간 30명까지 볼 수 있습니다. ").endsWith("부터 다시 볼 수 있습니다.");
        assertThat(refused.body()).doesNotContain("infolimit-member-0");
        assertThat(alerts(admin)).singleElement().asString()
                .contains("infolimit-hour", "1시간 30명").doesNotContain("infolimit-member");

        // The same member again takes nothing, the rest of the administrator's work goes on, and others are not held.
        assertThat(status(WITHDRAWN, withdrawn, "infolimit-hour")).isEqualTo(200);
        assertThat(send(request("/admin/members", "infolimit-hour", PASSWORD).header("Accept", "text/html")).statusCode())
                .isEqualTo(200);
        admin("infolimit-other", AdminRole.ADMIN);
        assertThat(status(MEMBERS, members.get(0), "infolimit-other")).isEqualTo(200);

        // Still going on right after: counted once.
        assertThat(status(MEMBERS, members.get(0), "infolimit-hour")).isEqualTo(429);
        assertThat(alerts(admin)).hasSize(1);
    }

    @Test
    void whatWasSeenOverAnHourAgoLeavesTheHourButNotTheDay() throws Exception {
        var admin = admin("infolimit-day", AdminRole.SUPER_ADMIN);
        seen(admin, 1000, 239, Duration.ofHours(5));
        seen(admin, 2000, 50, Duration.ofHours(25));
        assertThat(status(MEMBERS, members.get(0), "infolimit-day")).as("the 240th today").isEqualTo(200);
        var refused = view(MEMBERS, members.get(1), "infolimit-day");
        assertThat(refused.statusCode()).isEqualTo(429);
        assertThat(refused.body()).contains("하루 240명까지");
        assertThat(alerts(admin)).singleElement().asString().contains("infolimit-day", "하루 240명");

        // Once the oldest has left the day, there is room for one.
        jdbcTemplate.update("UPDATE admin_audit_logs SET created_at = ? WHERE user_id = ? AND target_id = '-1000'",
                stored(Duration.ofHours(25)), admin.getUser().getId());
        assertThat(status(MEMBERS, members.get(1), "infolimit-day")).isEqualTo(200);
        assertThat(status(MEMBERS, members.get(2), "infolimit-day")).isEqualTo(429);
    }

    @Test
    void theEditDialogCountsTogetherWithTheList() throws Exception {
        var admin = admin("infolimit-edit", AdminRole.ADMIN);
        seen(admin, 1, 29, Duration.ofMinutes(10));
        assertThat(sendJson("POST", MEMBERS + members.get(1) + "/info/edit", "infolimit-edit", PASSWORD, "").statusCode()).isEqualTo(200);
        assertThat(status(MEMBERS, members.get(1), "infolimit-edit")).as("the same member").isEqualTo(200);
        assertThat(status(MEMBERS, members.get(2), "infolimit-edit")).isEqualTo(429);
        assertThat(sendJson("POST", MEMBERS + members.get(2) + "/info/edit", "infolimit-edit", PASSWORD, "").statusCode()).isEqualTo(429);
    }

    @Test
    void askingInParallelDoesNotPassTheLimit() throws Exception {
        var admin = admin("infolimit-rush", AdminRole.ADMIN);
        seen(admin, 1, 25, Duration.ofMinutes(10));
        // Signed in before, so that all requests arrive together.
        assertThat(status(MEMBERS, members.get(33), "infolimit-rush")).isEqualTo(200);
        var statuses = InParallel.run(12, n -> status(MEMBERS, members.get(n), "infolimit-rush"));
        assertThat(statuses).containsOnly(200, 429);
        assertThat(statuses.stream().filter(status -> status == 200)).hasSize(4);
        assertThat(alerts(admin)).hasSize(1);
    }

    private AdminUser admin(String username, AdminRole role) {
        var admin = admins.save(new AdminUser(users.save(new User(username, encoder.encode(PASSWORD))), role));
        return role == AdminRole.SUPER_ADMIN ? admin : grantAllAdminMenus(admin);
    }

    /** {@code count} other members (ids not in use, from {@code -from} down) the administrator saw {@code ago}. */
    private void seen(AdminUser admin, int from, int count, Duration ago) {
        for (int i = 0; i < count; i++) {
            jdbcTemplate.update("""
                    INSERT INTO admin_audit_logs (user_id, admin_user_id, action, http_method, path, target_type, target_id, created_at)
                    VALUES (?, ?, 'MEMBER_INFO_VIEW', 'POST', '/api/admin/members/{id}/info', 'MEMBER', ?, ?)""",
                    admin.getUser().getId(), admin.getId(), String.valueOf(-from - i), stored(ago));
        }
    }

    /** A time {@code ago} as the application stores it. */
    private LocalDateTime stored(Duration ago) {
        return LocalDateTime.ofInstant(Instant.now().minus(ago), storageTimeZone.zone());
    }

    private List<String> alerts(AdminUser admin) {
        return jdbcTemplate.query("SELECT title, message FROM admin_alerts WHERE kind = ? AND alert_key IN (?, ?) ORDER BY id",
                (row, n) -> row.getString(1) + " / " + row.getString(2),
                PersonalViewPace.KIND, "hour:" + admin.getId(), "day:" + admin.getId());
    }

    private int status(String path, Long id, String username) throws Exception {
        return view(path, id, username).statusCode();
    }

    private HttpResponse<String> view(String path, Long id, String username) throws Exception {
        return sendJson("POST", path + id + "/info", username, PASSWORD, "");
    }
}
