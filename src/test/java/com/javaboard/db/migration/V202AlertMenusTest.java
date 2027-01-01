package com.javaboard.db.migration;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** V202 puts 차단 알림 first in "차단" and 시스템 알림 below 시스템 상태, and keeps who may see and confirm alerts. */
class V202AlertMenusTest extends AdminMenuMigrationTestSupport {

    @Test
    void eachMenuGoesToItsPlace() {
        var migrate = site(202, "v202-block", "사이트", "차단", "관리자");
        menus("차단", "ip-blocks", "bot-block");
        menus("관리자", "rate-limits", "system-status", "job-runs");
        migrate.run();
        assertThat(menusIn("차단")).containsExactly("block-alerts", "ip-blocks", "bot-block");
        assertThat(menusIn("관리자")).containsExactly("rate-limits", "system-status", "system-alerts", "job-runs");
    }

    @Test
    void withoutThatGroupItGoesBesideThrottlingAndANewDatabaseIsLeftAlone() {
        var migrate = site(202, "v202-renamed", "보안", "관리자");
        menus("보안", "ip-blocks", "rate-limits");
        menus("관리자", "system-status");
        migrate.run();
        assertThat(menusIn("보안")).containsExactly("block-alerts", "ip-blocks", "rate-limits");

        site(202, "v202-new").run();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM admin_menu_positions", Integer.class)).isZero();
    }

    @Test
    void whoeverCouldSeeOrConfirmAlertsStillCan() {
        var migrate = site(202, "v202-permissions");
        rule("system-status", "READ", "7");
        rule("system-status", "MANAGE", "7");
        rule("system-status", "READ", "8");
        rule("rate-limits", "READ", "9");
        migrate.run();
        assertThat(rules("block-alerts")).containsExactly("7 MANAGE", "7 READ", "8 READ");
        assertThat(rules("system-alerts")).containsExactly("7 MANAGE", "7 READ", "8 READ");
        assertThat(rules("system-status")).containsExactly("7 MANAGE", "7 READ", "8 READ");
    }
}
