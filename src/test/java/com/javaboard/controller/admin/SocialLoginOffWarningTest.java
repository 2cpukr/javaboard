package com.javaboard.controller.admin;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserOAuthAccount;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserOAuthAccountRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.security.social.SocialLoginSettings;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.support.SocialWebTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Turning off an SNS login on the settings screen warns how many members could then no longer sign in (only with that
 * SNS: no password, no other SNS still offered); saving is not blocked. Counts are compared before and after this
 * class's own members, since other classes in the context link SNS accounts too.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SocialLoginOffWarningTest extends SocialWebTest {

    private static final String PASSWORD = "Warn!pass1";
    private static final String ADMIN = "slw-admin";

    @Autowired private SettingCache settingCache;

    @Autowired private UserRepository userRepository;
    @Autowired private AdminUserRepository adminUserRepository;
    @Autowired private UserOAuthAccountRepository links;
    @Autowired private SiteSettingRepository settings;
    @Autowired private SocialLoginSettings socialSettings;
    @Autowired private PasswordEncoder passwordEncoder;

    @BeforeAll
    void seedAdmin() {
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
    }

    private List<String> warnings(String key, String value) throws Exception {
        var response = send(request("/api/admin/settings/warnings?key=" + key + "&value="
                + URLEncoder.encode(value, StandardCharsets.UTF_8), ADMIN, PASSWORD));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return JsonPath.read(response.body(), "$");
    }

    /** The number in the warning for turning Kakao off, 0 when there is none. */
    private long kakaoOnly() throws Exception {
        var found = warnings("social.kakao.enabled", "false");
        if (found.isEmpty()) {
            return 0;
        }
        var matcher = Pattern.compile("카카오로만 로그인하는 회원이 (\\d+)명 있습니다").matcher(found.getFirst());
        assertThat(matcher.find()).as(found.getFirst()).isTrue();
        return Long.parseLong(matcher.group(1));
    }

    private User member(String username, String password, String... providers) {
        var user = new User(username, password == null ? null : passwordEncoder.encode(password));
        userRepository.save(user);
        for (var provider : providers) {
            links.save(new UserOAuthAccount(user, provider, username + "-" + provider, null));
        }
        return user;
    }

    private void allow(String provider, String value) {
        var setting = settings.findById(SocialLoginSettings.key(provider)).orElseThrow();
        setting.setSettingValue(value);
        settings.saveAndFlush(setting);
        settingCache.onSaved(new SiteSettingChangedEvent(setting.getSettingKey()));
    }

    @Test
    void turningOffAnSnsWarnsHowManyMembersSignInOnlyWithIt() throws Exception {
        long before = kakaoOnly();
        member("slw-only", null, "kakao");
        member("slw-password", PASSWORD, "kakao");
        member("slw-two", null, "kakao", "naver");
        member("slw-gone", null, "kakao");
        jdbcTemplate.update("UPDATE users SET status = ? WHERE username = 'slw-gone'", MemberStatus.WITHDRAWN.name());

        assertThat(kakaoOnly()).isEqualTo(before + 1);
        assertThat(warnings("social.kakao.enabled", "false").getFirst())
                .contains("끄면 이 회원들은 로그인할 수 없습니다", "비밀번호를 정했거나 다른 SNS를 함께 연결한 회원은 괜찮습니다");
        assertThat(warnings("social.kakao.enabled", "true")).as("turning on").isEmpty();
        assertThat(warnings("social.kakao.enabled", "maybe")).as("a value the setting refuses").isEmpty();
        assertThat(warnings("site.title", "false")).as("another setting").isEmpty();

        try {
            allow("naver", "false");
            assertThat(kakaoOnly()).as("naver is no longer a way in").isEqualTo(before + 2);
            assertThat(warnings("social.naver.enabled", "false")).as("naver is already off").isEmpty();
        } finally {
            allow("naver", "true");
        }
    }

    @Test
    void onlyAdministratorsWithTheSettingsMenuAsk() throws Exception {
        member("slw-member", PASSWORD);
        var response = send(request("/api/admin/settings/warnings?key=social.kakao.enabled&value=false", "slw-member",
                PASSWORD));
        assertThat(response.statusCode()).isIn(401, 403);
    }
}
