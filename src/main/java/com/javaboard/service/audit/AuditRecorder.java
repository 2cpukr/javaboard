package com.javaboard.service.audit;

import com.javaboard.domain.audit.AdminAuditLog;
import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.audit.AuditActionType;
import com.javaboard.domain.audit.AuditLogKind;
import com.javaboard.domain.audit.AuditOrigin;
import com.javaboard.domain.audit.BoardAuditLog;
import com.javaboard.domain.audit.MemberAuditLog;
import com.javaboard.domain.audit.SecurityAuditLog;
import com.javaboard.domain.member.User;
import com.javaboard.repository.audit.AdminAuditLogRepository;
import com.javaboard.repository.audit.BoardAuditLogRepository;
import com.javaboard.repository.audit.MemberAuditLogRepository;
import com.javaboard.repository.audit.SecurityAuditLogRepository;
import com.javaboard.repository.mcp.McpClientRepository;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.security.app.AppTokenAuthentication;
import com.javaboard.service.modulelog.ModuleLogRecord;
import com.javaboard.service.modulelog.ModuleLogRouter;
import jakarta.persistence.EntityManager;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Writes audit rows, each kind to its own table ({@link AuditLogKind}): administrators' changes, members' account
 * actions and board writing join the caller's transaction, so the log and the change commit or roll back together;
 * sign-ins and security failures are written in their own. An action handed to the wrong method, or one not known
 * to {@link AuditActions} (a site repository adds its own with an {@link AuditActionSource}), fails. No
 * credentials, request bodies or query strings are stored. Sign-ins and failures at a module's addresses go to the
 * module's own records ({@link ModuleLogRouter}). Reading the logs is {@link AuditLogReader}.
 */
@Service
public class AuditRecorder {

    private final AdminAuditLogRepository adminLogs;
    private final MemberAuditLogRepository memberLogs;
    private final BoardAuditLogRepository boardLogs;
    private final SecurityAuditLogRepository securityLogs;
    private final CurrentAdmin currentAdmin;
    private final EntityManager entityManager;
    private final AuditActions actions;
    private final ModuleLogRouter modules;
    private final McpClientRepository aiApps;

    public AuditRecorder(AdminAuditLogRepository adminLogs, MemberAuditLogRepository memberLogs,
                         BoardAuditLogRepository boardLogs, SecurityAuditLogRepository securityLogs,
                         CurrentAdmin currentAdmin, EntityManager entityManager, AuditActions actions,
                         ModuleLogRouter modules, McpClientRepository aiApps) {
        this.aiApps = aiApps;
        this.modules = modules;
        this.adminLogs = adminLogs;
        this.memberLogs = memberLogs;
        this.boardLogs = boardLogs;
        this.securityLogs = securityLogs;
        this.currentAdmin = currentAdmin;
        this.entityManager = entityManager;
        this.actions = actions;
    }

    /**
     * Records a successful action by the signed-in administrator in the caller's transaction,
     * so the log and the change commit or roll back together.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordAdminAction(AuditActionType action, String targetId) {
        recordAdminAction(action, targetId, null);
    }

    /** {@link #recordAdminAction(AuditActionType, String)} with more detail (never secrets or personal data). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordAdminAction(AuditActionType action, String targetId, String detail) {
        require(action, AuditLogKind.ADMIN);
        var admin = currentAdmin.require();
        adminLogs.save(new AdminAuditLog(admin.getUser(), admin, action, targetId, currentOrigin(),
                actorDetail(admin.getUser(), detail)));
    }

    /**
     * Records an administrator action the server took by itself (a scheduled job, e.g. purging withdrawn members after
     * the waiting days) in the caller's transaction: no account and no request, {@code system=true} first in the detail.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordSystemAction(AuditActionType action, String targetId, String detail) {
        require(action, AuditLogKind.ADMIN);
        adminLogs.save(new AdminAuditLog(null, null, action, targetId, AuditOrigin.NONE,
                detail != null ? "system=true, " + detail : "system=true"));
    }

    /**
     * Records a successful action a member took on their own account (sign-up, profile change, withdrawal) in the
     * caller's transaction. The member is the actor; there is no administrator.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordMemberAction(AuditActionType action, User member) {
        recordMemberAction(action, member, null);
    }

    /** {@link #recordMemberAction(AuditActionType, User)} with more detail, e.g. {@code provider=naver} for SNS links. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordMemberAction(AuditActionType action, User member, String detail) {
        require(action, AuditLogKind.MEMBER);
        memberLogs.save(new MemberAuditLog(member, action, currentOrigin(), actorDetail(member, detail)));
    }

    /**
     * Records what a member did on a board (a post, a comment, or moderating someone else's) in the caller's
     * transaction: the member is the actor, {@code targetId} the post or comment. A request of an AI app (MCP connector)
     * is recorded with that app.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordBoardAction(AuditActionType action, User member, Long boardId, Long targetId, String detail) {
        require(action, AuditLogKind.BOARD);
        var aiApp = AppTokenAuthentication.currentMcpClientId();
        boardLogs.save(new BoardAuditLog(member, action, boardId, targetId, currentOrigin(), actorDetail(member, detail))
                .doneWith(aiApp));
        if (aiApp != null) {
            aiApps.markWritten(aiApp); // its name stays for this row
        }
    }

    /** The same for what the site did on a board by itself: nobody's account, no request, {@code system=true} first in the detail. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordBoardSystemAction(AuditActionType action, Long boardId, Long targetId, String detail) {
        require(action, AuditLogKind.BOARD);
        boardLogs.save(new BoardAuditLog(null, action, boardId, targetId, AuditOrigin.NONE, "system=true, " + detail));
    }

    /**
     * Records a successful sign-in (who, from where) in its own transaction; there is no business change to join.
     * {@code action} is LOGIN_SUCCESS or ADMIN_LOGIN_SUCCESS (forms) or SOCIAL_LOGIN_SUCCESS (SNS, {@code detail}
     * names the provider).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordLoginSuccess(AuditAction action, Long userId, String ipAddress, String userAgent, String detail) {
        require(action, AuditLogKind.SECURITY);
        var module = modules.current();
        if (module.isPresent()) {
            modules.write(module.get(), ModuleLogRecord.security(ModuleLogRecord.Kind.SIGN_IN, action.name(), detail, false,
                    action.path(), userId, ipAddress, userAgent));
            return;
        }
        securityLogs.save(new SecurityAuditLog(entityManager.getReference(User.class, userId), action, action.path(), true,
                new AuditOrigin(ipAddress, userAgent), detail));
    }

    /** Records an authentication or authorization failure in its own transaction, so it stays when the request fails. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordSecurityFailure(AuditAction action, String path, String reason, String ipAddress, String userAgent) {
        recordSecurityFailure(action, path, reason, ipAddress, userAgent, null);
    }

    /**
     * Like {@link #recordSecurityFailure(AuditAction, String, String, String, String)}, naming the account the attempt
     * was made on ({@code userId}, null when unknown), so the member sees it in their sign-in history.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordSecurityFailure(AuditAction action, String path, String reason, String ipAddress, String userAgent,
                                      Long userId) {
        require(action, AuditLogKind.SECURITY);
        var module = modules.current();
        if (module.isPresent()) {
            var kind = action == AuditAction.LOGIN_FAILURE ? ModuleLogRecord.Kind.SIGN_IN : ModuleLogRecord.Kind.REFUSED;
            modules.write(module.get(), ModuleLogRecord.security(kind, action.name(), reason, true, path, userId, ipAddress,
                    userAgent));
            return;
        }
        var account = userId == null ? null : entityManager.getReference(User.class, userId);
        securityLogs.save(new SecurityAuditLog(account, action, path, false, new AuditOrigin(ipAddress, userAgent), reason));
    }

    private void require(AuditActionType action, AuditLogKind kind) {
        if (!actions.known(action)) {
            throw new IllegalArgumentException(action.name() + " is not a known audit action (add it with an AuditActionSource)");
        }
        if (action.kind() != kind) {
            throw new IllegalArgumentException(action.name() + " is a " + action.kind() + " audit action, not " + kind);
        }
    }

    /**
     * The actor's username first, so the row says who it was even without reading the account; once the member is
     * purged it is replaced by their alias ({@code AuditLogMemberCleaner}).
     */
    private static String actorDetail(User actor, String detail) {
        if (actor == null) {
            // A visitor (a 상담 문의 from someone without an account): the origin's IP says who.
            return detail != null ? "visitor=true, " + detail : "visitor=true";
        }
        return "username=" + actor.getUsername() + (detail != null ? ", " + detail : "");
    }

    /** Where the current request comes from (IP and User-Agent); {@link AuditOrigin#NONE} outside a request. */
    public static AuditOrigin currentOrigin() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            var request = attributes.getRequest();
            return new AuditOrigin(request.getRemoteAddr(), request.getHeader(HttpHeaders.USER_AGENT));
        }
        return AuditOrigin.NONE;
    }
}
