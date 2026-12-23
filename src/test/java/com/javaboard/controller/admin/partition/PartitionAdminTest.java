package com.javaboard.controller.admin.partition;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.partition.PartitionedTable;
import com.javaboard.service.partition.PartitionedTables;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The DB partition screen (super administrators only). H2 has no partitions, so the catalog ({@link PartitionedTables})
 * is a stand-in here: the screen lists what it gives, a past month is dropped (detached, dropped, audited), the
 * current month, unknown tables and board partitions are refused. The real catalog and DDL are checked on PostgreSQL
 * ({@code PostgresFlywayMigrationTest}).
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PartitionAdminTest extends WebIntegrationTest {

    private static final String PASSWORD = "Partition!pass1";
    private static final String API = "/api/admin/partitions/";
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyyMM");
    private static final PartitionedTable SEARCH_LOGS = new PartitionedTable("search_logs", "created_at", false);
    private static final PartitionedTable ARTICLES = new PartitionedTable("articles", "board_id", true);

    @MockitoBean
    private PartitionedTables tables;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private StorageTimeZone storageTimeZone;

    private YearMonth current;

    @BeforeAll
    void seed() {
        adminUserRepository.save(new AdminUser(userRepository.save(
                new User("partition-super", passwordEncoder.encode(PASSWORD))), AdminRole.SUPER_ADMIN));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(userRepository.save(
                new User("partition-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
    }

    @BeforeEach
    void catalog() {
        current = YearMonth.now(storageTimeZone.zone());
        clearInvocations(tables);
        when(tables.all()).thenReturn(List.of(ARTICLES, SEARCH_LOGS));
        when(tables.byMonth()).thenReturn(List.of(SEARCH_LOGS));
        when(tables.byBoard()).thenReturn(List.of(ARTICLES));
        when(tables.partitions(SEARCH_LOGS)).thenReturn(List.of(
                partition(current.minusMonths(26), 1200, 81920), partition(current.minusMonths(25), -1, 8192),
                partition(current.minusMonths(24), 7, 8192), partition(current.minusMonths(1), 7, 8192),
                partition(current, 30, 16384), partition(current.plusMonths(1), 0, 8192)));
        when(tables.partitions(ARTICLES)).thenReturn(List.of(
                new PartitionedTables.Partition("articles_b3", 10, 32768),
                new PartitionedTables.Partition("articles_default", 0, 8192)));
    }

    private static PartitionedTables.Partition partition(YearMonth month, long rows, long bytes) {
        return new PartitionedTables.Partition("search_logs_p" + month.format(MONTH), rows, bytes);
    }

    private HttpResponse<String> drop(String username, String table, YearMonth month) throws Exception {
        return drop(username, table, month.format(MONTH));
    }

    private HttpResponse<String> drop(String username, String table, String month) throws Exception {
        var request = request(API + table + "/" + month, username, PASSWORD).method("DELETE", HttpRequest.BodyPublishers.noBody());
        return send(withCsrf(request, username, PASSWORD));
    }

    @Test
    void superAdministratorsSeeEveryPartitionedTableAndOnlyPastMonthsCanGo() throws Exception {
        var admin = browser();
        login(admin, "partition-super", PASSWORD);
        var page = get(admin, "/admin/partitions");
        assertThat(page.statusCode()).isEqualTo(200);
        var past = "search_logs_p" + current.minusMonths(26).format(MONTH);
        assertThat(page.body()).contains("DB 파티션", "search_logs", "articles", "월별", "게시판별", "게시판 3", "기본",
                "지난 달", "보관 중", "이번 달", "예정", "1,200", "80KB", "data-name=\"" + past + "\"",
                "data-id=\"search_logs/" + current.minusMonths(25).format(MONTH) + "\"");
        assertThat(page.body().split("class=\"drop-partition", -1)).as("two months past the 24 kept").hasSize(3);

        var dropped = drop("partition-super", "search_logs", current.minusMonths(26));
        assertThat(dropped.statusCode()).as(dropped.body()).isEqualTo(204);
        verify(tables).execute("ALTER TABLE \"search_logs\" DETACH PARTITION \"" + past + "\"");
        verify(tables).execute("DROP TABLE \"" + past + "\"");
        assertThat(lastAudit("PARTITION_DROP")).containsEntry("target_id", past)
                .satisfies(row -> assertThat(String.valueOf(row.get("detail"))).contains("rows=1200", "bytes=81920"));
    }

    /** The traces of what a stolen account did last month cannot be removed with it. */
    @Test
    void aMonthStillInItsPeriodStays() throws Exception {
        for (int ago : new int[]{1, 24}) {
            var refused = drop("partition-super", "search_logs", current.minusMonths(ago));
            assertThat(refused.statusCode()).as("%d months ago", ago).isEqualTo(409);
            assertThat(refused.body()).contains("보관 기간(24개월)이 지나지 않아 지울 수 없습니다.");
        }
        verify(tables, never()).execute(anyString());
    }

    @Test
    void theCurrentMonthLaterMonthsBoardPartitionsAndUnknownOnesStay() throws Exception {
        assertThat(drop("partition-super", "search_logs", current).statusCode()).isEqualTo(409);
        assertThat(drop("partition-super", "search_logs", current.plusMonths(1)).statusCode()).isEqualTo(409);
        assertThat(drop("partition-super", "search_logs", current.minusMonths(5)).statusCode()).as("no such partition").isEqualTo(404);
        assertThat(drop("partition-super", "articles", current.minusMonths(26)).statusCode()).as("by board").isEqualTo(404);
        assertThat(drop("partition-super", "users", current.minusMonths(26)).statusCode()).isEqualTo(404);
        assertThat(drop("partition-super", "search_logs", "2026-1").statusCode()).isEqualTo(404);
        verify(tables, never()).execute(anyString());
    }

    @Test
    void otherAdministratorsCannotUseTheMenuEvenWithEveryMenuGranted() throws Exception {
        var admin = browser();
        login(admin, "partition-admin", PASSWORD);
        assertThat(get(admin, "/admin/partitions").statusCode()).isEqualTo(403);
        assertThat(get(admin, "/admin/dashboard").body()).doesNotContain("href=\"/admin/partitions\"");
        assertThat(drop("partition-admin", "search_logs", current.minusMonths(26)).statusCode()).isEqualTo(403);
        verify(tables, never()).execute(anyString());
    }
}
