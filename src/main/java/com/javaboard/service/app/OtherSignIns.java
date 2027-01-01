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
 * Ends a member's sign-ins on other devices while the browser or app in use stays signed in: the browsers
 * under the old name when the username changes, and "다른 기기 모두 로그아웃" of apps installed before 2027-01-01 (the
 * pages and newer apps end one device at a time, {@link SignInDevices}). Web sessions are found by the username they
 * were signed in with.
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
     * Asked from the app: its own sign-in {@code keepAppSessionId} stays, every browser and other app is ended. Audited
     * as MEMBER_SIGN_OUT_OTHERS.
     */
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
