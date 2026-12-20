package com.javaboard.controller.admin.audit;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.service.audit.AuditActions;
import com.javaboard.service.audit.SiteAuditActionsTest;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AuditActionBadgesTest {

    private final AuditActionBadges badges = new AuditActionBadges(new AuditActions(List.of(SiteAuditActionsTest.SOURCE)));

    @Test
    void everyAuditActionHasItsOwnBadgeColor() {
        for (var action : AuditAction.values()) {
            assertThat(badges.classesFor(action.name())).as(action.name()).isNotEqualTo(AuditActionBadges.OTHER);
        }
    }

    @Test
    void aSiteActionHasItsOwnColorOrTheNeutralOne() {
        assertThat(badges.classesFor("SITE_TEST_UPDATE")).isEqualTo("bg-indigo-50 text-indigo-700 ring-indigo-200");
        assertThat(badges.classesFor("SITE_TEST_MEMBER")).isEqualTo(AuditActionBadges.OTHER);
    }

    @Test
    void unknownOrMissingActionsGetTheNeutralColor() {
        assertThat(badges.classesFor("SETTING_DELETE")).isEqualTo(AuditActionBadges.OTHER);
        assertThat(badges.classesFor(null)).isEqualTo(AuditActionBadges.OTHER);
    }
}
