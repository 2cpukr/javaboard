package com.javaboard.service.audit;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.audit.AuditLogKind;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What the audit log screens call the actions and the changed records (audit-names/core.txt). */
class AuditNamesTest {

    private final AuditNames names = new AuditNames(List.of());

    @Test
    void everyActionAndKindOfRecordHasAKoreanName() {
        for (var action : AuditAction.values()) {
            assertThat(names.action(action.name())).as(action.name()).isNotEqualTo(action.name()).matches(".*[가-힣].*");
            if (action.targetType() != null) {
                assertThat(names.target(action.targetType(), null)).as(action.targetType()).isNotEqualTo(action.targetType());
            }
        }
    }

    /** The choice of actions on a screen would show the same words twice. */
    @Test
    void noTwoActionsOfOneTableShareAName() {
        for (var kind : AuditLogKind.values()) {
            assertThat(Arrays.stream(AuditAction.values()).filter(action -> action.kind() == kind)
                    .map(action -> names.action(action.name())).toList()).as(kind.name()).doesNotHaveDuplicates();
        }
    }

    @Test
    void wordsFindTheActionsNamedWithThem() {
        assertThat(names.actionsNamed("otp")).containsExactly("ADMIN_OTP_DISABLE", "ADMIN_OTP_ENABLE", "ADMIN_OTP_RESET");
        assertThat(names.actionsNamed("없는말")).isEmpty();
    }

    @Test
    void aRecordIsCalledByItsKindNumberAndWhatItsOwnerSays() {
        var boards = new AuditTargetName() {
            @Override public String type() { return "BOARD"; }
            @Override public Optional<String> name(String id) { return id.equals("3") ? Optional.of("자유게시판") : Optional.empty(); }
        };
        var named = new AuditNames(List.of(boards));
        assertThat(named.namedTarget("BOARD", "3")).isEqualTo("자유게시판 (게시판 #3)");
        assertThat(named.namedTarget("BOARD", "4")).as("deleted since").isEqualTo("게시판 #4");
        assertThat(named.namedTarget("SITE_SETTING", "site.title")).isEqualTo("사이트 설정 site.title");
        assertThat(named.namedTarget("SITE_OWN_TYPE", null)).as("no name: as it is").isEqualTo("SITE_OWN_TYPE");
    }

    @Test
    void aSitesFileAddsToTheCoresAndMayNotNameACodeTwice() {
        var site = new AuditNames("[actions]\nA_B = 가\n[]\n[actions]\nC_D = 나\n[targets]\nT = 다", List.of());
        assertThat(site.action("C_D")).isEqualTo("나");
        assertThat(site.target("T", "7")).isEqualTo("다 #7");
        assertThatThrownBy(() -> new AuditNames("[actions]\nA = 가\n[]\n[actions]\nA = 나", List.of())).hasMessageContaining("twice");
        assertThatThrownBy(() -> new AuditNames("A = 가", List.of())).hasMessageContaining("Not an audit name");
    }
}
