package com.javaboard.controller.admin.slowquery;

import com.javaboard.config.StatementWatch;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.domain.slowquery.SlowQuery;
import com.javaboard.domain.slowquery.SlowQueryKind;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.repository.slowquery.SlowQueryRepository;
import com.javaboard.service.slowquery.SlowQueryLog;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.sql.SQLException;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The slow query records: a statement slower than the threshold is kept with where it ran (the request without its
 * query string, or the server itself) and without its values, statements the database cancelled are told apart by
 * their SQLSTATE, and super administrators see the records on "느린 쿼리 기록" (all, cancelled, slow). Usernames start
 * with "slowq-".
 */
class SlowQueryTest extends WebIntegrationTest {

    private static final String PASSWORD = "Slowq!pass1";

    @Autowired
    private StatementWatch watch;

    @Autowired
    private SlowQueryLog recorder;

    @Autowired
    private SlowQueryRepository queries;

    @Autowired
    private UserRepository users;

    @Autowired
    private AdminUserRepository adminUsers;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void clean() {
        recorder.flush();
        queries.deleteAllInBatch();
    }

    @AfterEach
    void settingsThreshold() {
        recorder.apply();
        recorder.flush();
        queries.deleteAllInBatch();
    }

    /** Every statement counts as slow from here on. */
    private void everythingIsSlow() {
        watch.watch(recorder, Duration.ofNanos(1));
    }

    private List<SlowQuery> written() {
        recorder.apply();
        recorder.flush();
        return queries.findAll();
    }

    @Test
    void aStatementSlowerThanTheThresholdIsKeptWithoutItsValues() {
        assertThat(jdbcTemplate.queryForObject("select 1", Integer.class)).isEqualTo(1);
        assertThat(written()).as("faster than the setting's three seconds").isEmpty();

        everythingIsSlow();
        jdbcTemplate.queryForList("select setting_key from site_settings where setting_value = 'secret text' and setting_key = ?", "x");

        // Only this statement: reading the threshold setting itself (tests read settings without a cache) is kept too.
        assertThat(written()).filteredOn(query -> query.getStatement().contains("where setting_value =")).singleElement()
                .satisfies(query -> {
                    assertThat(query.getKind()).isEqualTo(SlowQueryKind.SLOW);
                    assertThat(query.getOrigin()).isEqualTo("서버 내부 작업");
                    assertThat(query.getUserId()).isNull();
                    assertThat(query.getStatement())
                            .isEqualTo("select setting_key from site_settings where setting_value = '?' and setting_key = ?");
                    assertThat(query.getCreatedAt()).isNotNull();
                });
    }

    @Test
    void aRequestsStatementsSayWhichPageWithoutTheQueryString() throws Exception {
        everythingIsSlow();
        assertThat(get(browser(), "/login?from=secret-token").statusCode()).isEqualTo(200);

        assertThat(written()).extracting(SlowQuery::getOrigin).contains("GET /login")
                .noneMatch(origin -> origin.contains("secret-token"));
    }

    @Test
    void cancelledStatementsAreToldApartByTheDatabasesAnswer() {
        var cancelled = new SQLException("canceling statement due to statement timeout", "57014");
        var lock = new SQLException("canceling statement due to lock timeout", "55P03");
        var wrapped = new SQLException("batch failed", "08000");
        wrapped.setNextException(lock);

        assertThat(outcome(cancelled)).isEqualTo(StatementWatch.Outcome.STATEMENT_TIMEOUT);
        assertThat(outcome(lock)).isEqualTo(StatementWatch.Outcome.LOCK_TIMEOUT);
        assertThat(outcome(wrapped)).isEqualTo(StatementWatch.Outcome.LOCK_TIMEOUT);
        assertThat(outcome(new SQLException("duplicate key", "23505"))).isNull();
    }

    private static StatementWatch.Outcome outcome(SQLException error) {
        return StatementWatch.outcome(error);
    }

    @Test
    void superAdministratorsSeeTheRecordsAllCancelledOrSlow() throws Exception {
        adminUsers.save(new AdminUser(users.save(new User("slowq-super", passwordEncoder.encode(PASSWORD))), AdminRole.SUPER_ADMIN));
        adminUsers.save(new AdminUser(users.save(new User("slowq-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN));
        recorder.statement(StatementWatch.Outcome.STATEMENT_TIMEOUT, "select a.id from articles a where a.title like ?", Duration.ofSeconds(30));
        recorder.statement(StatementWatch.Outcome.LOCK_TIMEOUT, "update articles set comment_count = comment_count + 1 where id = ?", Duration.ofSeconds(10));
        recorder.statement(StatementWatch.Outcome.SLOW, "select u.id from users u where u.username = 'somebody'", Duration.ofMillis(3300));

        var admin = browser();
        login(admin, "slowq-super", PASSWORD);
        var all = get(admin, "/admin/slow-queries").body();
        assertThat(all).contains("느린 쿼리 기록", "전체 (3)", "취소됨 (2)", "느림 (1)", "쿼리 시간 초과", "잠금 대기 초과",
                "30.0초", "10.0초", "3.3초", "서버 내부 작업", "where a.title like ?", "u.username = &#39;?&#39;")
                .doesNotContain("somebody");
        assertThat(get(admin, "/admin/slow-queries?view=cancelled").body()).contains("30.0초", "10.0초").doesNotContain("3.3초");
        assertThat(get(admin, "/admin/slow-queries?view=slow").body()).contains("3.3초").doesNotContain("30.0초");

        var other = browser();
        login(other, "slowq-admin", PASSWORD);
        assertThat(get(other, "/admin/slow-queries").statusCode()).as("super administrators only").isEqualTo(403);
    }
}
