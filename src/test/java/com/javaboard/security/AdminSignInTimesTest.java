package com.javaboard.security;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/** The admin header's sign-in times beside the name. The account is "seen-admin" (contexts are shared). */
class AdminSignInTimesTest extends WebIntegrationTest {

    private static final String NAME = "seen-admin";
    private static final String PASSWORD = "Seen!pass12";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private DisplayTime displayTime;

    @Test
    void theHeaderTellsThisAdminSignInAndTheOneBefore() throws Exception {
        var user = userRepository.save(new User(NAME, passwordEncoder.encode(PASSWORD)));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(user, AdminRole.ADMIN)));

        var first = browser();
        login(first, NAME, PASSWORD);
        assertThat(get(first, "/admin/dashboard").body()).contains("지난 로그인 기록 없음", "이번 로그인 ");

        // The first sign-in was three days ago; the same account on the member side since then is not an admin sign-in.
        var before = Instant.now().minus(Duration.ofDays(3));
        var row = jdbcTemplate.queryForMap("SELECT id, created_at FROM security_audit_logs WHERE user_id = ? "
                + "AND action = 'ADMIN_LOGIN_SUCCESS'", user.getId());
        var stored = ((Timestamp) row.get("CREATED_AT")).toLocalDateTime().minusDays(3);
        jdbcTemplate.update("UPDATE security_audit_logs SET created_at = ? WHERE id = ?", stored, row.get("ID"));
        loginMember(browser(), NAME, PASSWORD);

        var second = browser();
        login(second, NAME, PASSWORD);
        var page = get(second, "/admin/dashboard").body();
        assertThat(page).contains("지난 로그인 " + displayTime.formatDayTime(before).substring(0, 5))
                .contains("이번 로그인 " + displayTime.formatDayTime(Instant.now()).substring(0, 5))
                .doesNotContain("기록 없음");
        // The name stands right before 로그아웃, after the second sign-in steps.
        assertThat(page.indexOf("github-link")).isLessThan(page.indexOf("admin-name"));
        assertThat(page.indexOf("admin-name")).isLessThan(page.indexOf("class=\"logout\""));
    }
}
