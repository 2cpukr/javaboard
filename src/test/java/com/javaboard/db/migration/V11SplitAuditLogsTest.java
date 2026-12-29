package com.javaboard.db.migration;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.audit.AuditLogKind;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * V11 moves each existing audit row to the table of its action's {@link AuditLogKind} (one row per action, so an
 * action missing from V11's lists stays behind and fails here) and gives administrators who could read the audit log
 * the same level on the three new log menus.
 */
class V11SplitAuditLogsTest {

    private static final Map<AuditLogKind, String> TABLES = Map.of(AuditLogKind.ADMIN, "admin_audit_logs",
            AuditLogKind.MEMBER, "member_audit_logs", AuditLogKind.BOARD, "board_audit_logs",
            AuditLogKind.SECURITY, "security_audit_logs");

    /** Actions added after V11: they never had rows in the old table, so V11 does not know them. */
    private static final Set<AuditAction> AFTER_V11 = EnumSet.of(AuditAction.BANNER_GROUP_CREATE,
            AuditAction.BANNER_GROUP_UPDATE, AuditAction.BANNER_GROUP_DELETE, AuditAction.BANNER_CREATE,
            AuditAction.BANNER_UPDATE, AuditAction.BANNER_DELETE, AuditAction.MESSAGE_SEND, AuditAction.MESSAGE_BLOCK,
            AuditAction.MESSAGE_UNBLOCK, AuditAction.MEMBER_CONSENT_UPDATE, AuditAction.MEMBER_BIO_UPDATE, AuditAction.MEMBER_COLLECTION_UPDATE, AuditAction.SITE_COLLECTION_CREATE,
            AuditAction.SITE_COLLECTION_ASSIGN, AuditAction.SITE_COLLECTION_DELETE, AuditAction.SITE_COLLECTION_UPDATE, AuditAction.SITE_COLLECTION_MANAGE, AuditAction.SITE_COLLECTION_TAKEDOWN, AuditAction.MEMBER_ICON_UPDATE, AuditAction.ARTICLE_COPY,
            AuditAction.ARTICLE_MOVE, AuditAction.ARTICLE_LINK_CHANGE, AuditAction.COMMENT_LINK_CHANGE, AuditAction.TURNSTILE_FAILURE, AuditAction.MEMBER_PASSWORD_RESET, AuditAction.ATTENDANCE_DELETE,
            AuditAction.ATTENDANCE_ADMIN_DELETE, AuditAction.DAILY_VOTE_DELETE, AuditAction.DAILY_VOTE_ADMIN_REMOVE, AuditAction.ARTICLE_SECRET, AuditAction.COMMENT_SECRET, AuditAction.BOARD_SECRET_UPDATE,
            AuditAction.TURNSTILE_UNAVAILABLE, AuditAction.POPUP_CREATE, AuditAction.POPUP_UPDATE, AuditAction.POPUP_DELETE,
            AuditAction.EMAIL_DOMAIN_BLOCK_CREATE, AuditAction.EMAIL_DOMAIN_BLOCK_UPDATE, AuditAction.EMAIL_DOMAIN_BLOCK_DELETE,
            AuditAction.PARTITION_DROP, AuditAction.POPULAR_ARTICLE_BLOCK, AuditAction.POPULAR_ARTICLE_UNBLOCK,
            AuditAction.MEMBER_EMAIL_VERIFY, AuditAction.MAIL_TEST, AuditAction.BOARD_SKIN_OPTIONS_UPDATE, AuditAction.BOARD_WRITE_TEXTS_UPDATE,
            AuditAction.QNA_ANSWER_CHOOSE, AuditAction.MARKET_STATUS_CHANGE, AuditAction.JOB_CLOSE,
            AuditAction.ADMIN_OTP_ENABLE, AuditAction.ADMIN_OTP_DISABLE, AuditAction.ADMIN_OTP_RESET,
            AuditAction.REPORT_STATUS_UPDATE, AuditAction.REPORT_HANDLE, AuditAction.MEMBER_MCP_CONNECT,
            AuditAction.MEMBER_MCP_DISCONNECT, AuditAction.MEMBER_MCP_HIDDEN_UPDATE, AuditAction.MCP_BOARDS_UPDATE,
            AuditAction.MEMBER_SIGN_OUT_OTHERS, AuditAction.MEMBER_SIGN_OUT_DEVICE,
            AuditAction.MCP_CONNECTION_DELETE, AuditAction.ARTICLE_GLOBAL_NOTICE,
            AuditAction.ADMIN_USER_APPOINT, AuditAction.ADMIN_USER_DISMISS, AuditAction.MARKETING_LINK_REFUSED,
            AuditAction.MARKETING_CREATE, AuditAction.MARKETING_CANCEL, AuditAction.MARKETING_DELETE,
            AuditAction.MARKETING_STOP, AuditAction.MARKETING_RECALL,
            AuditAction.REPORT_FALSE_MARK, AuditAction.MEMBER_INFO_VIEW, AuditAction.WITHDRAWN_MEMBER_INFO_VIEW,
            AuditAction.POINT_GIFT, AuditAction.ARTICLE_PERSONAL_VIEW, AuditAction.LOG_MEMBER_VIEW,
            AuditAction.LOG_ADDRESS_VIEW, AuditAction.ARTICLE_SETTLE,
            AuditAction.ARTICLE_COMMENTS_CLOSE);

    private static List<AuditAction> v11Actions() {
        return Arrays.stream(AuditAction.values()).filter(action -> !AFTER_V11.contains(action)).toList();
    }

    @Test
    void rowsMoveToTheirKindsTableAndAuditLogReadersKeepEveryLog() {
        var dataSource = new SingleConnectionDataSource(
                "jdbc:h2:mem:v11-split-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE", "sa", "", true);
        var jdbc = new JdbcTemplate(dataSource);
        var v5 = new V5__Seed_admin_menu_permissions(new StorageTimeZone("Asia/Seoul"));
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").javaMigrations(v5)
                .target("10").load().migrate();
        jdbc.update("INSERT INTO users (username, password_hash) VALUES ('v11-member', 'x')");
        long user = jdbc.queryForObject("SELECT id FROM users WHERE username = 'v11-member'", Long.class);
        for (var action : v11Actions()) {
            jdbc.update("INSERT INTO admin_access_logs (user_id, action, http_method, path, target_type, target_id, "
                            + "success, ip_address, user_agent, detail, created_at) "
                            + "VALUES (?, ?, 'POST', '/somewhere', 'THING', '42', ?, '10.0.0.1', 'agent', ?, "
                            + "TIMESTAMP '2026-01-02 03:04:05')",
                    user, action.name(), action != AuditAction.LOGIN_FAILURE, "username=v11-member");
        }
        String rule = "INSERT INTO acl_policies (resource_type, resource_key, action, subject_type, subject_key, effect, "
                + "priority, created_at) VALUES ('ADMIN_MENU', ?, ?, 'ADMIN', ?, 'ALLOW', 100, TIMESTAMP '2026-01-01 00:00:00')";
        jdbc.update(rule, "audit-logs", "READ", "7");
        jdbc.update(rule, "audit-logs", "MANAGE", "7");
        jdbc.update(rule, "settings", "READ", "8");

        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").javaMigrations(v5).load().migrate();

        for (var action : v11Actions()) {
            for (var table : TABLES.entrySet()) {
                int rows = jdbc.queryForObject("SELECT count(*) FROM " + table.getValue() + " WHERE action = ?",
                        Integer.class, action.name());
                assertThat(rows).as("%s in %s", action, table.getValue()).isEqualTo(table.getKey() == action.kind() ? 1 : 0);
            }
        }
        assertThat(jdbc.queryForMap("SELECT * FROM security_audit_logs WHERE action = 'LOGIN_FAILURE'"))
                .containsEntry("user_id", user).containsEntry("path", "/somewhere").containsEntry("success", false)
                .containsEntry("ip_address", "10.0.0.1").containsEntry("detail", "username=v11-member");
        assertThat(jdbc.queryForMap("SELECT * FROM board_audit_logs WHERE action = 'COMMENT_DELETE'"))
                .containsEntry("target_type", "THING").containsEntry("target_id", "42").containsEntry("board_id", null);
        assertThat(String.valueOf(jdbc.queryForObject("SELECT created_at FROM member_audit_logs WHERE action = "
                + "'MEMBER_REGISTER'", Object.class))).startsWith("2026-01-02 03:04:05");

        assertThat(jdbc.queryForList("SELECT resource_key || ':' || action || ':' || subject_key FROM acl_policies",
                String.class)).containsExactlyInAnyOrder("audit-logs:READ:7", "audit-logs:MANAGE:7", "settings:READ:8",
                "member-audit-logs:READ:7", "member-audit-logs:MANAGE:7", "board-audit-logs:READ:7",
                "board-audit-logs:MANAGE:7", "security-logs:READ:7", "security-logs:MANAGE:7");
    }
}
