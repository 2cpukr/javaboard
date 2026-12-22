package com.javaboard.service.app;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.repository.app.AppSessionRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.MemberLookup;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ends a member's sign-ins on other devices while the browser or app in use stays signed in: "다른 기기 모두 로그아웃"
 * on 마이페이지 and in the app. Web sessions are found by the username they were signed in with.
 */
@Service
public class OtherSignIns {

    private final FindByIndexNameSessionRepository<? extends Session> webSessions;
    private final AppSessionRepository appSessions;
    private final MemberLookup members;
    private final AuditRecorder auditRecorder;

    public OtherSignIns(FindByIndexNameSessionRepository<? extends Session> webSessions, AppSessionRepository appSessions,
                        MemberLookup members, AuditRecorder auditRecorder) {
        this.webSessions = webSessions;
        this.appSessions = appSessions;
        this.members = members;
        this.auditRecorder = auditRecorder;
    }

    /**
     * Ends every sign-in of the member but the web session {@code keepSessionId}: other browsers, the app and AI apps.
     * Audited as MEMBER_SIGN_OUT_OTHERS.
     */
    @Transactional
    public void end(Long userId, String keepSessionId) {
        var user = members.requireActive(userId);
        appSessions.deleteByUserId(userId);
        auditRecorder.recordMemberAction(AuditAction.MEMBER_SIGN_OUT_OTHERS, user);
        endWeb(user.getUsername(), keepSessionId);
    }

    /** As {@link #end}, asked from the app: its own sign-in {@code keepAppSessionId} stays, every browser is ended. */
    @Transactional
    public void endFromApp(Long userId, Long keepAppSessionId) {
        var user = members.requireActive(userId);
        appSessions.deleteByUserIdExcept(userId, keepAppSessionId);
        auditRecorder.recordMemberAction(AuditAction.MEMBER_SIGN_OUT_OTHERS, user);
        endWeb(user.getUsername(), null);
    }

    /**
     * Ends the web sessions signed in as {@code username} but {@code keepSessionId} ({@code null}: all of them). Also
     * called when the username changes ({@link UsernameChange}).
     */
    void endWeb(String username, String keepSessionId) {
        webSessions.findByPrincipalName(username).keySet().stream()
                .filter(id -> !id.equals(keepSessionId))
                .forEach(webSessions::deleteById);
    }
}
