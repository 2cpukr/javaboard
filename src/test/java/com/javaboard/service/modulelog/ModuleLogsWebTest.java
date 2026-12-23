package com.javaboard.service.modulelog;

import com.javaboard.domain.security.AdminRole;
import com.javaboard.security.admin.AdminEntrance;
import com.javaboard.service.errorlog.NotFoundCounter;
import com.javaboard.service.modulelog.jobs.ModuleJob;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A module that keeps its own records ({@link ModuleLogs}) gets everything about its addresses and its admin door, and
 * the site's logs nothing of it; the site's own addresses stay the site's. Usernames start with "module-log-".
 */
class ModuleLogsWebTest extends WebIntegrationTest {

    private static final String PASSWORD = "Admin!pass12";
    private static final List<ModuleLogRecord> KEPT = new CopyOnWriteArrayList<>();

    @TestConfiguration
    static class Module {

        @Bean
        ModuleLogs testModuleLogs() {
            return new ModuleLogs() {
                @Override
                public boolean ownsPath(String path) {
                    return path.equals("/module-log-door") || path.startsWith("/module-log-shop/");
                }

                @Override
                public String jobPackage() {
                    return ModuleLogsWebTest.class.getPackageName() + ".jobs";
                }

                @Override
                public void write(ModuleLogRecord record) {
                    KEPT.add(record);
                }

                @Override
                public long signInFailuresSince(Instant since) {
                    return KEPT.stream().filter(record -> record.kind() == ModuleLogRecord.Kind.SIGN_IN && record.failed()).count();
                }
            };
        }

        @Bean
        AdminEntrance testModuleDoor() {
            return new AdminEntrance() {
                @Override
                public String path() {
                    return "module-log-door";
                }

                @Override
                public String menuPrefix() {
                    return "member-";
                }

                @Override
                public String label() {
                    return "모듈 관리";
                }
            };
        }

        @Bean
        Broken brokenPages() {
            return new Broken();
        }
    }

    @RestController
    static class Broken {

        @GetMapping({"/module-log-shop/broken", "/module-log-site/broken"})
        String broken() {
            throw new IllegalStateException("module-log-broken");
        }
    }

    @Autowired private NotFoundCounter notFound;
    @Autowired private ModuleLogRouter router;

    @BeforeEach
    void nothingKeptYet() {
        KEPT.clear();
    }

    private long rows(String table) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
    }

    @Test
    void errorsAndUnknownAddressesGoToWhoseAddressTheyAre() throws Exception {
        members().member("module-log-member", PASSWORD, "모듈기록");
        long errors = rows("error_logs");
        assertThat(send(request("/module-log-shop/broken", "module-log-member", PASSWORD)).statusCode()).isEqualTo(500);
        assertThat(rows("error_logs")).isEqualTo(errors);
        assertThat(KEPT).singleElement().satisfies(record -> {
            assertThat(record.kind()).isEqualTo(ModuleLogRecord.Kind.SERVER_ERROR);
            assertThat(record.path()).isEqualTo("/module-log-shop/broken");
            assertThat(record.detail()).contains("module-log-broken");
            assertThat(record.userId()).isEqualTo(members().id("module-log-member"));
        });
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM admin_alerts WHERE message LIKE '%/module-log-shop/%'",
                Long.class)).isZero();
        assertThat(send(request("/module-log-site/broken", "module-log-member", PASSWORD)).statusCode()).isEqualTo(500);
        assertThat(rows("error_logs")).isEqualTo(errors + 1);

        KEPT.clear();
        notFound.flush();
        send(request("/module-log-shop/none", "module-log-member", PASSWORD));
        send(request("/module-log-shop/none2", "module-log-member", PASSWORD));
        notFound.flush();
        assertThat(KEPT).singleElement().satisfies(record -> {
            assertThat(record.kind()).isEqualTo(ModuleLogRecord.Kind.NOT_FOUND);
            assertThat(record.count()).isEqualTo(2);
        });
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM not_found_logs WHERE last_path LIKE '/module-log-shop/%'",
                Long.class)).isZero();
    }

    @Test
    void signInsAtTheModulesDoorAreTheModules() throws Exception {
        members().admin("module-log-admin", PASSWORD, AdminRole.SUPER_ADMIN);
        long before = rows("security_audit_logs");
        try (var client = browser()) {
            submitLogin(client, "/module-log-door/login", "module-log-admin", "wrong-password");
        }
        try (var client = browser()) {
            submitLogin(client, "/module-log-door/login", "module-log-admin", PASSWORD);
        }
        assertThat(rows("security_audit_logs")).isEqualTo(before);
        assertThat(KEPT).extracting(ModuleLogRecord::what).containsSubsequence("LOGIN_FAILURE", "ADMIN_LOGIN_SUCCESS");
        assertThat(router.signInFailuresSince(Instant.EPOCH)).isEqualTo(1);
        try (var client = browser()) {
            submitLogin(client, ADMIN_LOGIN, "module-log-admin", PASSWORD);
        }
        assertThat(rows("security_audit_logs")).isGreaterThan(before);
    }

    @Test
    void jobsAreFoundByTheirPackage() {
        assertThat(router.ofJob(ModuleLogsWebTest.class)).isEmpty();
        assertThat(router.ofJob(ModuleJob.class)).isPresent();
        assertThat(router.current()).isEmpty();
    }
}
