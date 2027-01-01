package com.javaboard.db.migration;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** V209 puts 메일 요청 통계 where the records were, with the records right below, and whoever saw the one sees both. */
class V209MailRequestProblemsTest extends AdminMenuMigrationTestSupport {

    @Test
    void theStatisticsTakeThePlaceOfTheRecords() {
        var migrate = site(209, "v209-places", "감사 기록", "관리자");
        menus("감사 기록", "security-logs", "mail-requests", "slow-queries");
        menus("관리자", "system-status", "job-runs");
        migrate.run();
        assertThat(menusIn("감사 기록")).containsExactly("security-logs", "mail-request-stats", "mail-requests", "slow-queries");
        assertThat(menusIn("관리자")).containsExactly("system-status", "job-runs");

        site(209, "v209-new").run();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM admin_menu_positions", Integer.class)).isZero();
    }

    @Test
    void whoeverCouldSeeTheRecordsSeesBoth() {
        var migrate = site(209, "v209-permissions");
        rule("mail-requests", "READ", "7");
        rule("mail-requests", "MANAGE", "7");
        rule("rate-limits", "READ", "9");
        migrate.run();
        assertThat(rules("mail-request-stats")).containsExactly("7 MANAGE", "7 READ");
        assertThat(rules("mail-requests")).containsExactly("7 MANAGE", "7 READ");
    }
}
