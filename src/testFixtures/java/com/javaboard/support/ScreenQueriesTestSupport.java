package com.javaboard.support;

import com.javaboard.domain.security.AdminRole;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.TestPropertySource;

import java.net.http.HttpClient;
import java.util.List;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every screen that opens without choosing a thing first ({@link SiteAddresses#screens}), with the kept copies on as in
 * production, runs at most {@value #MOST} statements. A new screen is covered without a change here; one over the limit
 * reads in one query what it asks for in several (AGENTS.md "3"). That a list costs the same whatever its rows is
 * checked by the feature's own {@code *QueriesTest}. A site repository extends it too, so its screens are looked at
 * with its templates and pages. Usernames start with "sq-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestPropertySource(properties = {
        "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.javaboard.support.SqlLog",
        "javaboard.settings.cache-ttl=60s", "javaboard.board.settings-cache-ttl=60s", "javaboard.acl.rules-cache-ttl=60s",
        "javaboard.banner.cache-ttl=60s", "javaboard.popup.cache-ttl=60s", "javaboard.site.logo.cache-ttl=60s", "javaboard.admin.keys-cache-ttl=60s",
        "javaboard.member.settings-cache-ttl=60s", "javaboard.presence.count-cache=60s"})
public abstract class ScreenQueriesTestSupport extends WebIntegrationTest {

    private static final int MOST = 20;
    private static final String PASSWORD = "Screen!pass1";

    @Autowired
    private ApplicationContext context;

    @BeforeAll
    void seed() {
        members().member("sq-member", PASSWORD, "화면쿼리회원");
        members().admin("sq-admin", PASSWORD, AdminRole.SUPER_ADMIN);
        for (var feature : List.of("point.enabled", "point.gift_enabled", "minigame.snail.enabled", "minigame.sutda.enabled", "minigame.vote.enabled",
                "member.collection_enabled", "mcp.member_enabled")) {
            siteSettings().put(feature, "true");
        }
    }

    @Test
    void everyMemberScreenRunsFewStatements() throws Exception {
        var member = browser();
        loginMember(member, "sq-member", PASSWORD);
        assertThat(over(member, false)).isEmpty();
    }

    @Test
    void everyAdminScreenRunsFewStatements() throws Exception {
        var admin = browser();
        login(admin, "sq-admin", PASSWORD);
        assertThat(over(admin, true)).isEmpty();
    }

    /** The screens over the limit with their number of statements (the fewest of a few loads: background jobs run too). */
    private TreeMap<String, Integer> over(HttpClient client, boolean admin) throws Exception {
        var over = new TreeMap<String, Integer>();
        for (var path : SiteAddresses.screens(context, admin)) {
            assertThat(get(client, path).statusCode()).as(path).isLessThan(500);
            int fewest = Integer.MAX_VALUE;
            for (int i = 0; i < 3 && fewest > MOST; i++) {
                fewest = Math.min(fewest, SqlLog.during(() -> get(client, path)).size());
            }
            if (fewest > MOST) {
                over.put(path, fewest);
            }
        }
        return over;
    }
}
