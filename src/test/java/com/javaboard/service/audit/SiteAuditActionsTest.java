package com.javaboard.service.audit;

import com.javaboard.service.modulelog.ModuleLogRouter;
import com.javaboard.domain.audit.AdminAuditLog;
import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.audit.AuditActionType;
import com.javaboard.domain.audit.AuditLogKind;
import com.javaboard.domain.audit.MemberAuditLog;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.mcp.McpClientRepository;
import com.javaboard.repository.audit.AdminAuditLogRepository;
import com.javaboard.repository.audit.BoardAuditLogRepository;
import com.javaboard.repository.audit.MemberAuditLogRepository;
import com.javaboard.repository.audit.SecurityAuditLogRepository;
import com.javaboard.security.CurrentAdmin;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A site repository's own audit actions ({@link AuditActionSource}) are known, listed, and recorded like the core's. */
public class SiteAuditActionsTest {

    /** Actions a site would declare as an enum. */
    public enum SiteAction implements AuditActionType {
        SITE_TEST_UPDATE(AuditLogKind.ADMIN, "PUT", "/api/admin/site-test", "SITE_TEST", "bg-indigo-50 text-indigo-700 ring-indigo-200"),
        SITE_TEST_MEMBER(AuditLogKind.MEMBER, "POST", "/site-test", null, null);

        private final AuditLogKind kind;
        private final String httpMethod;
        private final String path;
        private final String targetType;
        private final String badge;

        SiteAction(AuditLogKind kind, String httpMethod, String path, String targetType, String badge) {
            this.kind = kind;
            this.httpMethod = httpMethod;
            this.path = path;
            this.targetType = targetType;
            this.badge = badge;
        }

        @Override public AuditLogKind kind() { return kind; }
        @Override public String httpMethod() { return httpMethod; }
        @Override public String path() { return path; }
        @Override public String targetType() { return targetType; }
        @Override public String badgeClasses() { return badge; }
    }

    public static final AuditActionSource SOURCE = () -> List.of(SiteAction.values());

    private final AuditActions actions = new AuditActions(List.of(SOURCE));

    @Test
    void siteActionsAreListedAfterTheCoresOnTheirTable() {
        var admin = actions.names(AuditLogKind.ADMIN);
        assertThat(admin).contains(AuditAction.SITE_SETTING_UPDATE.name()).endsWith("SITE_TEST_UPDATE");
        assertThat(actions.names(AuditLogKind.MEMBER)).endsWith("SITE_TEST_MEMBER");
        assertThat(actions.known(SiteAction.SITE_TEST_UPDATE)).isTrue();
        assertThat(new AuditActions(List.of()).known(SiteAction.SITE_TEST_UPDATE)).isFalse();
    }

    @Test
    void namesMustBeUniqueAndSecurityActionsStayTheCores() {
        AuditActionSource clash = () -> List.of(new Named("SITE_SETTING_UPDATE", AuditLogKind.ADMIN));
        assertThatThrownBy(() -> new AuditActions(List.of(clash))).hasMessageContaining("defined twice");
        AuditActionSource security = () -> List.of(new Named("SITE_LOGIN", AuditLogKind.SECURITY));
        assertThatThrownBy(() -> new AuditActions(List.of(security))).hasMessageContaining("security");
        AuditActionSource longName = () -> List.of(new Named("X".repeat(61), AuditLogKind.ADMIN));
        assertThatThrownBy(() -> new AuditActions(List.of(longName))).hasMessageContaining("longer");
    }

    @Test
    void theRecorderWritesASiteActionToItsTableAndRefusesUnknownOnes() {
        var adminLogs = mock(AdminAuditLogRepository.class);
        var memberLogs = mock(MemberAuditLogRepository.class);
        var currentAdmin = mock(CurrentAdmin.class);
        var user = new User("site-audit-admin", "x");
        when(currentAdmin.require()).thenReturn(new AdminUser(user, AdminRole.ADMIN));
        var recorder = new AuditRecorder(adminLogs, memberLogs, mock(BoardAuditLogRepository.class),
                mock(SecurityAuditLogRepository.class), currentAdmin, mock(EntityManager.class), actions,
                mock(ModuleLogRouter.class), mock(McpClientRepository.class));

        recorder.recordAdminAction(SiteAction.SITE_TEST_UPDATE, "7", "field=title");
        var saved = ArgumentCaptor.forClass(AdminAuditLog.class);
        verify(adminLogs).save(saved.capture());
        assertThat(saved.getValue().getAction()).isEqualTo("SITE_TEST_UPDATE");
        assertThat(saved.getValue().getPath()).isEqualTo("/api/admin/site-test");
        assertThat(saved.getValue().getTargetType()).isEqualTo("SITE_TEST");
        assertThat(saved.getValue().getTargetId()).isEqualTo("7");

        recorder.recordMemberAction(SiteAction.SITE_TEST_MEMBER, user);
        verify(memberLogs).save(org.mockito.ArgumentMatchers.any(MemberAuditLog.class));

        assertThatThrownBy(() -> recorder.recordMemberAction(SiteAction.SITE_TEST_UPDATE, user))
                .hasMessageContaining("is a ADMIN audit action");
        var unknown = new Named("SITE_UNKNOWN", AuditLogKind.ADMIN);
        assertThatThrownBy(() -> recorder.recordAdminAction(unknown, "1")).hasMessageContaining("not a known audit action");
    }

    private record Named(String name, AuditLogKind kind) implements AuditActionType {
        @Override public String httpMethod() { return null; }
        @Override public String path() { return null; }
        @Override public String targetType() { return null; }
    }
}
