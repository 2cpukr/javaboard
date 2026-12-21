package com.javaboard.controller.admin;

import com.javaboard.support.SqlLog;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Admin pages read their rows in a fixed number of queries: the settings screen reads every setting once (not once
 * per group), the policy documents once, board names come from memory, lists of posts read no post text, and a
 * member list that fits on one page is not counted.
 */
@TestPropertySource(properties = {
        "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.javaboard.support.SqlLog",
        "javaboard.settings.cache-ttl=60s", "javaboard.board.settings-cache-ttl=60s"})
class AdminPageQueriesTest extends AdminWebTestSupport {

    @Test
    void adminPagesReadTheirRowsOnce() throws Exception {
        var cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            login(client, "test-super-admin");
            for (var path : List.of("/admin/settings", "/admin/policies", "/admin/points", "/admin/popular-articles",
                    "/admin/reports", "/admin/search-stats", "/admin/board-audit-logs", "/admin/members",
                    "/admin/dashboard")) {
                client.send(htmlRequest(path).build(), HttpResponse.BodyHandlers.ofString());
                int[] status = new int[1];
                var sql = SqlLog.during(() -> status[0] = client.send(htmlRequest(path).build(),
                        HttpResponse.BodyHandlers.ofString()).statusCode());
                assertThat(status[0]).as(path).isEqualTo(200);
                // No query per settings group; the policy texts and switches in one query (other settings are read
                // by key here because the tests keep no setting in memory).
                assertThat(sql).as(path).noneMatch(s -> s.contains("ss1_0.group_id is null"));
                assertThat(sql.stream().filter(s -> s.contains("ss1_0.setting_key in (")).count()).as(path)
                        .isLessThanOrEqualTo(1);
                assertThat(sql).as(path).noneMatch(s -> s.contains(" from boards "))
                        .noneMatch(s -> s.contains(".content,") && s.contains(" from articles "))
                        .noneMatch(s -> s.startsWith("select count(") && s.contains(" from users "));
                assertThat(sql.stream().filter(s -> s.contains(" from security_audit_logs ")).count()).as(path)
                        .isLessThanOrEqualTo(1);
            }
        }
    }
}
