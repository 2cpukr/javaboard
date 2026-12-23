package com.javaboard.controller.admin;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.audit.AuditOrigin;
import com.javaboard.domain.audit.SecurityAuditLog;
import com.javaboard.domain.member.User;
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

    /**
     * A log searched by a whole username or IP address is answered by an index: that account's or address's rows only
     * (not those of a longer username), without the word looked for in every row. Of a masked value only the shown start
     * of an address finds rows, never part of a username.
     */
    @Test
    void aWholeUsernameOrAddressIsNotLookedForInEveryLogRow() throws Exception {
        var account = saveAdmin("log-words", "x", "ADMIN", "ACTIVE", true).getUser();
        var longer = saveAdmin("log-words-2", "x", "ADMIN", "ACTIVE", true).getUser();
        var mine = signIn(account, "10.77.1.1");
        var theirs = signIn(longer, "10.77.1.12");
        try (var client = HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL)).build()) {
            login(client, "test-super-admin");
            for (var whole : List.of("log-words", "10.77.1.1", "log-words%20LOGIN_SUCCESS")) {
                var html = new String[1];
                var sql = SqlLog.during(() -> html[0] = search(client, whole));
                assertThat(html[0]).as(whole).contains(">" + mine.getId() + "</td>", "찾은 기록 1건")
                        .doesNotContain(">" + theirs.getId() + "</td>");
                assertThat(sql).as(whole).filteredOn(s -> s.contains(" from security_audit_logs ")).isNotEmpty()
                        .noneMatch(s -> !whole.contains("%20") && s.contains(" like "))
                        .allMatch(s -> s.contains(whole.startsWith("log") ? ".user_id=?" : ".ip_address=?"));
            }
            assertThat(search(client, "10.77.1"))
                    .contains(">" + mine.getId() + "</td>", ">" + theirs.getId() + "</td>", "찾은 기록 2건");
            assertThat(search(client, "log-word"))
                    .doesNotContain(">" + mine.getId() + "</td>", ">" + theirs.getId() + "</td>");
        } finally {
            securityLogRepository.deleteAll(List.of(mine, theirs));
        }
    }

    private SecurityAuditLog signIn(User user, String ip) {
        return securityLogRepository.save(new SecurityAuditLog(user, AuditAction.LOGIN_SUCCESS, "/login", true,
                new AuditOrigin(ip, null), null));
    }

    private String search(HttpClient client, String words) throws Exception {
        return client.send(htmlRequest("/admin/security-logs?q=" + words).build(), HttpResponse.BodyHandlers.ofString()).body();
    }
}
