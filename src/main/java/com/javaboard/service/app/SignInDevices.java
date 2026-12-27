package com.javaboard.service.app;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.User;
import com.javaboard.repository.app.AppSessionRepository;
import com.javaboard.security.SessionAccountGuard;
import com.javaboard.security.SignedInBrowser;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.MemberLookup;
import com.javaboard.service.member.signin.UserAgentSummary;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * 로그인한 기기: where a member is signed in now (browsers, the member app, AI apps), and ending one of them. All the
 * others at once: {@link OtherSignIns}.
 */
@Service
public class SignInDevices {

    public enum Kind { COMPUTER, PHONE, AI }

    /**
     * @param key     names the sign-in to {@link #end}
     * @param used    when it was last used, as shown
     * @param current the browser or app asking
     */
    public record Device(String key, Kind kind, String name, String ipAddress, String used, boolean current) {
    }

    private record Found(Device device, Instant lastUsed) {
    }

    private static final String WEB = "web-";
    private static final String APP = "app-";

    private final FindByIndexNameSessionRepository<? extends Session> webSessions;
    private final AppSessionRepository appSessions;
    private final MemberLookup members;
    private final AuditRecorder auditRecorder;
    private final DisplayTime displayTime;

    public SignInDevices(FindByIndexNameSessionRepository<? extends Session> webSessions,
                         AppSessionRepository appSessions, MemberLookup members, AuditRecorder auditRecorder,
                         DisplayTime displayTime) {
        this.webSessions = webSessions;
        this.appSessions = appSessions;
        this.members = members;
        this.auditRecorder = auditRecorder;
        this.displayTime = displayTime;
    }

    /** The key of the web session {@code sessionId}. */
    public static String web(String sessionId) {
        return WEB + SignedInBrowser.key(sessionId);
    }

    /** The key of the app's sign-in {@code appSessionId}. */
    public static String app(Long appSessionId) {
        return APP + appSessionId;
    }

    /** The sign-ins that still work: the one asking ({@code current}, its key) first, then last used first. */
    @Transactional(readOnly = true)
    public List<Device> list(Long userId, String current) {
        return find(members.requireActive(userId), current);
    }

    /**
     * Ends the sign-in {@code key} of the member; audited as MEMBER_SIGN_OUT_DEVICE. False when there is none (ended
     * already, or not theirs) or it is the one asking, which has its own 로그아웃.
     */
    @Transactional
    public boolean end(Long userId, String key, String current) {
        var user = members.requireActive(userId);
        Optional<Device> chosen = find(user, current).stream()
                .filter(device -> device.key().equals(key) && !device.current()).findFirst();
        chosen.ifPresent(device -> {
            auditRecorder.recordMemberAction(AuditAction.MEMBER_SIGN_OUT_DEVICE, user, "device=" + device.name());
            if (key.startsWith(APP)) {
                appSessions.deleteOwn(Long.valueOf(key.substring(APP.length())), userId);
            } else {
                webSessions.findByPrincipalName(user.getUsername()).keySet().stream()
                        .filter(id -> key.equals(web(id))).forEach(webSessions::deleteById);
            }
        });
        return chosen.isPresent();
    }

    private List<Device> find(User user, String current) {
        var now = Instant.now();
        var fingerprint = SessionAccountGuard.fingerprint(user.getPasswordHash() == null ? "" : user.getPasswordHash());
        var found = new ArrayList<Found>();
        webSessions.findByPrincipalName(user.getUsername()).forEach((id, session) -> {
            if (SignedInBrowser.usable(session, fingerprint)) {
                var browser = SignedInBrowser.of(session);
                var name = UserAgentSummary.of(browser.userAgent());
                found.add(new Found(new Device(web(id), UserAgentSummary.phone(browser.userAgent())
                        ? Kind.PHONE : Kind.COMPUTER, name, browser.ipAddress(), used(browser.lastUsed(), now),
                        web(id).equals(current)), browser.lastUsed()));
            }
        });
        appSessions.findDevices(user.getId(), fingerprint, now).forEach(app -> {
            boolean ai = app.mcpClientId() != null;
            var name = app.deviceName() == null ? UserAgentSummary.of(app.userAgent())
                    : app.deviceName() + (ai ? ", AI 앱" : " 앱");
            found.add(new Found(new Device(app(app.id()), ai ? Kind.AI : Kind.PHONE, name, app.ipAddress(),
                    used(app.lastUsed(), now), app(app.id()).equals(current)), app.lastUsed()));
        });
        return found.stream().sorted(Comparator.comparing((Found each) -> !each.device().current())
                .thenComparing(Found::lastUsed, Comparator.reverseOrder())).map(Found::device).toList();
    }

    /** "방금", "12분 전", "3시간 전", and the date and time after a day. */
    private String used(Instant time, Instant now) {
        var ago = Duration.between(time, now);
        if (ago.toMinutes() < 1) {
            return "방금";
        }
        if (ago.toHours() < 1) {
            return ago.toMinutes() + "분 전";
        }
        return ago.toDays() < 1 ? ago.toHours() + "시간 전" : displayTime.formatMinutes(time).substring(5);
    }
}
