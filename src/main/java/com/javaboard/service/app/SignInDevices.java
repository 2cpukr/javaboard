package com.javaboard.service.app;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.User;
import com.javaboard.repository.app.AppSessionRepository;
import com.javaboard.security.SessionAccountGuard;
import com.javaboard.security.SignedInBrowser;
import com.javaboard.security.SignedInWith;
import com.javaboard.security.social.SocialProviders;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.MemberLookup;
import com.javaboard.service.member.signin.UserAgentSummary;
import com.javaboard.service.settings.DisplayTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 로그인한 기기: where a member is signed in now (browsers, the member app, AI apps), and ending one of them. All the
 * others at once: {@link OtherSignIns}.
 */
@Service
public class SignInDevices {

    private static final Logger log = LoggerFactory.getLogger(SignInDevices.class);

    public enum Kind { COMPUTER, PHONE, AI }

    /**
     * @param key     names the sign-in to {@link #end}
     * @param method  what it was signed in with ({@link SignedInWith#method}), {@code null} when not known and for an AI app
     * @param methodName the same as shown: "아이디", "네이버"
     * @param signedIn when it was signed in, as shown: 01-01 21:00
     * @param used    when it was last used, as shown
     * @param current the browser or app asking
     */
    public record Device(String key, Kind kind, String name, String method, String methodName,
                         String signedIn, String ipAddress, String used, boolean current) {

        /** The name without the system, where there is little room: "Chrome", "Android 앱". */
        public String shortName() {
            return name.split(", ")[0];
        }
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
    private final SocialProviders providers;

    public SignInDevices(FindByIndexNameSessionRepository<? extends Session> webSessions,
                         AppSessionRepository appSessions, MemberLookup members, AuditRecorder auditRecorder,
                         DisplayTime displayTime, SocialProviders providers) {
        this.providers = providers;
        this.webSessions = webSessions;
        this.appSessions = appSessions;
        this.members = members;
        this.auditRecorder = auditRecorder;
        this.displayTime = displayTime;
    }

    /** Who asks: the key of their own sign-in and, in a browser, its session. */
    public record Asking(String key, String webSessionId) {
    }

    /** The browser asking, by its session. */
    public static Asking web(String sessionId) {
        return new Asking(webKey(sessionId), sessionId);
    }

    private static String webKey(String sessionId) {
        return WEB + SignedInBrowser.key(sessionId);
    }

    /** The app asking, by its sign-in {@code appSessionId}. */
    public static Asking app(Long appSessionId) {
        return new Asking(appKey(appSessionId), null);
    }

    private static String appKey(Long appSessionId) {
        return APP + appSessionId;
    }

    /** The sign-ins that still work: the one asking ({@code current}) first, then last used first. */
    @Transactional(readOnly = true)
    public List<Device> list(Long userId, Asking current) {
        return find(members.requireActive(userId), current);
    }

    /**
     * Ends the sign-in {@code key} of the member; audited as MEMBER_SIGN_OUT_DEVICE. False when there is none (ended
     * already, or not theirs) or it is the one asking, which has its own 로그아웃.
     */
    @Transactional
    public boolean end(Long userId, String key, Asking current) {
        var user = members.requireActive(userId);
        Optional<Device> chosen = find(user, current).stream()
                .filter(device -> device.key().equals(key) && !device.current()).findFirst();
        chosen.ifPresent(device -> {
            auditRecorder.recordMemberAction(AuditAction.MEMBER_SIGN_OUT_DEVICE, user, "device=" + device.name());
            if (key.startsWith(APP)) {
                appSessions.deleteOwn(Long.valueOf(key.substring(APP.length())), userId);
            } else {
                webSessions.findByPrincipalName(user.getUsername()).keySet().stream()
                        .filter(id -> key.equals(webKey(id))).forEach(webSessions::deleteById);
            }
        });
        return chosen.isPresent();
    }

    private List<Device> find(User user, Asking current) {
        var now = Instant.now();
        var fingerprint = SessionAccountGuard.fingerprint(user.getPasswordHash() == null ? "" : user.getPasswordHash());
        var found = new ArrayList<Found>();
        webSessions(user, current, fingerprint).forEach((id, session) -> {
            if (id.equals(current.webSessionId()) || SignedInBrowser.usable(session, fingerprint)) {
                var browser = SignedInBrowser.of(session);
                var with = SignedInWith.of(session);
                var name = UserAgentSummary.of(browser.userAgent());
                found.add(new Found(new Device(webKey(id), UserAgentSummary.phone(browser.userAgent())
                        ? Kind.PHONE : Kind.COMPUTER, name, with.method(), providers.signInLabel(with.method()),
                        since(with.at()), browser.ipAddress(), used(browser.lastUsed(), now),
                        id.equals(current.webSessionId())), browser.lastUsed()));
            }
        });
        appSessions.findDevices(user.getId(), fingerprint, now).forEach(app -> {
            boolean ai = app.mcpClientId() != null;
            var name = app.deviceName() == null ? UserAgentSummary.of(app.userAgent())
                    : app.deviceName() + (ai ? ", AI 앱" : " 앱");
            found.add(new Found(new Device(appKey(app.id()), ai ? Kind.AI : Kind.PHONE, name,
                    app.signInMethod(), providers.signInLabel(app.signInMethod()), since(app.signedIn()), app.ipAddress(),
                    used(app.lastUsed(), now), appKey(app.id()).equals(current.key())), app.lastUsed()));
        });
        return found.stream().sorted(Comparator.comparing((Found each) -> !each.device().current())
                .thenComparing(Found::lastUsed, Comparator.reverseOrder())).map(Found::device).toList();
    }

    /**
     * The member's browser sessions, found by username, and always the one asking: it is signed in, whatever the look-up
     * says (a member saw no device at all, 2027-01-01). What kept it out goes to the log, without names.
     */
    private Map<String, Session> webSessions(User user, Asking current, String fingerprint) {
        Map<String, Session> found = new HashMap<>(webSessions.findByPrincipalName(user.getUsername()));
        var own = current.webSessionId();
        if (own == null) {
            return found;
        }
        boolean listed = found.containsKey(own);
        Session session = listed ? found.get(own) : webSessions.findById(own);
        if (session != null && (!listed || !SignedInBrowser.usable(session, fingerprint))) {
            log.warn("The session in use of user id {} was not among the devices: found by username {}, run out {}, password as kept {}",
                    user.getId(), listed, session.isExpired(), SignedInBrowser.usable(session, fingerprint));
            found.put(own, session);
        }
        return found;
    }

    private String since(Instant time) {
        return displayTime.formatMinutes(time).substring(5);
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
        return ago.toDays() < 1 ? ago.toHours() + "시간 전" : since(time);
    }
}
