package com.javaboard.controller.admin.minigame;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.minigame.commentbot.CommentBotSettings;
import com.javaboard.service.minigame.snail.SnailSettings;
import com.javaboard.service.settings.SiteSettingRegistry;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

/** 미니 게임: every game's settings on one admin screen, saved per game and only its own keys. Usernames start "minigame-". */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MiniGameAdminTest extends WebIntegrationTest {

    private static final String PASSWORD = "Minigame!pass1";

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private AdminUserRepository adminUserRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private SiteSettingRepository settings;
    @Autowired
    private SiteSettingRegistry registry;

    @BeforeAll
    void seed() {
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User("minigame-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
    }

    @AfterEach
    void reset() {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = 'false' WHERE setting_key = ?", SnailSettings.ENABLED_KEY);
        jdbcTemplate.update("UPDATE site_settings SET setting_value = '5' WHERE setting_key = ?", SnailSettings.SNAILS_KEY);
    }

    @Test
    void theScreenShowsEachGamesSettingsAndTheSettingsScreenLinksThere() throws Exception {
        var response = send(request("/admin/minigames", "minigame-admin", PASSWORD)
                .setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE).GET());
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("data-game=\"snail\"", "달팽이 경주", SnailSettings.SNAILS_KEY,
                SnailSettings.DAILY_PLAYS_KEY, "/games/snail", "data-game=\"sutda\"", "/games/sutda", "minigame.sutda.win_times", "사다리 타기", "data-game=\"comment-bot\"", "댓글 봇",
                CommentBotSettings.MEMBER_KEY);
        assertThat(registry.page(SnailSettings.ENABLED_KEY)).hasValue("/admin/minigames");
    }

    @Test
    void theCommentBotIsTypedByNicknameAndStaysWhenTheNicknameChanges() throws Exception {
        members().member("minigame-bot", null, "미니봇");
        var key = CommentBotSettings.MEMBER_KEY;
        assertThat(saveBot("미니봇")).isEqualTo(204);
        assertThat(settings.findById(key).orElseThrow().getSettingValue()).isEqualTo("minigame-bot");
        members().nickname("minigame-bot", "새미니봇");
        assertThat(screen()).contains("value=\"새미니봇\"");
        // The form asks about the nickname before it is saved, for settings that are a member only.
        assertThat(checkedBot(key, "새미니봇")).isEqualTo("{\"refused\":null}");
        assertThat(checkedBot(key, "minigame-bot")).contains("회원을 찾을 수 없습니다.");
        assertThat(checkedBot(CommentBotSettings.MESSAGE_KEY, "새미니봇")).contains("이 게임의 설정이 아닙니다.");
        assertThat(saveBot("새미니봇")).isEqualTo(204);
        assertThat(saveBot("minigame-bot")).as("no usernames").isEqualTo(400);
        assertThat(settings.findById(key).orElseThrow().getSettingValue()).isEqualTo("minigame-bot");
        assertThat(saveBot("")).isEqualTo(204);
        assertThat(settings.findById(key).orElseThrow().getSettingValue()).isEmpty();
    }

    private String checkedBot(String key, String nickname) throws Exception {
        return send(request("/api/admin/minigames/comment-bot/nickname?key=" + key + "&nickname="
                + java.net.URLEncoder.encode(nickname, java.nio.charset.StandardCharsets.UTF_8), "minigame-admin", PASSWORD).GET()).body();
    }

    private int saveBot(String nickname) throws Exception {
        return sendJson("PUT", "/api/admin/minigames/comment-bot", "minigame-admin", PASSWORD,
                "{\"" + CommentBotSettings.MEMBER_KEY + "\":\"" + nickname + "\"}").statusCode();
    }

    private String screen() throws Exception {
        return send(request("/admin/minigames", "minigame-admin", PASSWORD)
                .setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE).GET()).body();
    }

    @Test
    void aGamesSettingsAreSavedTogetherAndCheckedByTheirRules() throws Exception {
        var saved = sendJson("PUT", "/api/admin/minigames/snail", "minigame-admin", PASSWORD,
                "{\"" + SnailSettings.ENABLED_KEY + "\":\"true\",\"" + SnailSettings.SNAILS_KEY + "\":\"7\"}");
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(204);
        assertThat(settings.findById(SnailSettings.SNAILS_KEY).orElseThrow().getSettingValue()).isEqualTo("7");
        assertThat(settings.findById(SnailSettings.ENABLED_KEY).orElseThrow().getSettingValue()).isEqualTo("true");
        assertThat(lastAudit(AuditAction.SITE_SETTING_UPDATE.name())).containsEntry("target_id", SnailSettings.SNAILS_KEY);

        var tooMany = sendJson("PUT", "/api/admin/minigames/snail", "minigame-admin", PASSWORD,
                "{\"" + SnailSettings.SNAILS_KEY + "\":\"20\"}");
        assertThat(tooMany.statusCode()).isEqualTo(400);
        assertThat(settings.findById(SnailSettings.SNAILS_KEY).orElseThrow().getSettingValue()).isEqualTo("7");

        var times = "{\"" + SnailSettings.SECOND_TIMES_KEY + "\":\"%s\"}";
        assertThat(sendJson("PUT", "/api/admin/minigames/snail", "minigame-admin", PASSWORD, times.formatted("1.25")).body())
                .contains("소수 첫째 자리까지");
        assertThat(sendJson("PUT", "/api/admin/minigames/snail", "minigame-admin", PASSWORD, times.formatted("1.8")).statusCode())
                .isEqualTo(204);
        assertThat(screen()).contains("value=\"1.8\"", "step=\"0.1\"", "game-payback");
        assertThat(sendJson("PUT", "/api/admin/minigames/snail", "minigame-admin", PASSWORD, times.formatted("1.5")).statusCode())
                .isEqualTo(204);

        var otherKey = sendJson("PUT", "/api/admin/minigames/snail", "minigame-admin", PASSWORD, "{\"site.title\":\"바꿈\"}");
        assertThat(otherKey.statusCode()).isEqualTo(400);
        var noGame = sendJson("PUT", "/api/admin/minigames/nope", "minigame-admin", PASSWORD, "{}");
        assertThat(noGame.statusCode()).isEqualTo(404);
    }
}
