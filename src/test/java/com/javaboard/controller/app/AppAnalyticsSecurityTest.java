package com.javaboard.controller.app;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.service.analytics.SiteAnalytics;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What the app may send Google Analytics: nothing until an administrator turns it on, never a secret post or a 1:1
 * question, and a members-only post's title only when the site says so. Usernames start with "appga-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AppAnalyticsSecurityTest extends BoardWebTest {

    private String token;
    private String open;
    private String members;
    private String secret;
    private String mine;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("appga-writer", "앱통계쓴이"));
        var group = openGroup("appga_group", "앱 통계 그룹");
        var everyone = board(group, "appga_open", "앱 통계 공개", true);
        var closed = board(group, "appga_members", "앱 통계 회원", true);
        var own = board(group, "appga_own", "앱 통계 문의", true);
        for (var permission : new AclPermission[]{AclPermission.LIST, AclPermission.READ, AclPermission.WRITE}) {
            allow("BOARD", closed.getId(), permission, AclSubjectType.LEVEL, "2");
        }
        jdbcTemplate.update("UPDATE boards SET secret_mode = 'OPTIONAL' WHERE id = ?", everyone.getId());
        jdbcTemplate.update("UPDATE boards SET list_scope = 'OWN' WHERE id = ?", own.getId());
        token = appToken("appga-writer", PASSWORD);
        open = post("appga_open", "공개 글", false);
        members = post("appga_members", "회원 글", false);
        secret = post("appga_open", "비밀 글", true);
        mine = post("appga_own", "내 문의", false);
    }

    private String post(String board, String title, boolean hidden) throws Exception {
        var path = "/api/v1/boards/" + board + "/articles";
        var written = appCall("POST", path, token,
                "{\"title\":\"" + title + "\",\"content\":\"내용\",\"secret\":" + hidden + "}");
        assertThat(written.statusCode()).as(written.body()).isEqualTo(201);
        return path + "/" + JsonPath.<Number>read(written.body(), "$.id");
    }

    /** The screen name the app may send for the post; empty when it must send nothing. */
    private List<String> sent(String post) throws Exception {
        var page = appCall("GET", post, token, null);
        assertThat(page.statusCode()).as(page.body()).isEqualTo(200);
        return JsonPath.read(page.body(), "$[?(@.analyticsTitle)].analyticsTitle");
    }

    private boolean on() throws Exception {
        return JsonPath.read(appCall("GET", "/api/v1/app", null, null).body(), "$.analytics");
    }

    @Test
    void offUntilAnAdministratorTurnsItOn() throws Exception {
        siteSettings().set(SiteAnalytics.APP_KEY, "false");
        assertThat(on()).isFalse();
        assertThat(sent(open)).isEmpty();
        siteSettings().set(SiteAnalytics.APP_KEY, "true");
        assertThat(on()).isTrue();
        assertThat(sent(open)).containsExactly("공개 글");
    }

    @Test
    void titlesFollowTheWebsSettingsAndSecretPostsNeverGo() throws Exception {
        siteSettings().set(SiteAnalytics.APP_KEY, "true");
        assertThat(sent(members)).containsExactly("앱 통계 회원");
        assertThat(sent(secret)).isEmpty();
        assertThat(sent(mine)).isEmpty();

        siteSettings().set(SiteAnalytics.MEMBER_TITLES_KEY, "true");
        siteSettings().set(SiteAnalytics.PUBLIC_TITLES_KEY, "false");
        assertThat(sent(members)).containsExactly("회원 글");
        assertThat(sent(open)).containsExactly("앱 통계 공개");
        assertThat(sent(secret)).isEmpty();
        siteSettings().set(SiteAnalytics.MEMBER_TITLES_KEY, "false");
        siteSettings().set(SiteAnalytics.PUBLIC_TITLES_KEY, "true");
    }
}
