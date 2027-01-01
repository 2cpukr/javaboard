package com.javaboard.service.emergency;

import com.javaboard.service.settings.SuperAdminSettingChangedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Tells the recipients of 보안 경고 ({@link SecurityAlert}) who changed what, whenever a setting only super administrators
 * change gets another value (any screen: {@link SuperAdminSettingChangedEvent}) or a recipient of emergency alerts is
 * added, changed or deleted ({@link EmergencyAlertAdminService}). A stolen super administrator's account could otherwise
 * point the mail server elsewhere, or loosen the limits, unseen (so this mail goes through the server set before). What one transaction changes is one alert, sent once
 * it commits to those who were recipients before it, so taking a recipient off is told to that recipient too.
 */
@Component
public class SuperAdminChangeAlert {

    static final int MAX_LINES = 20;
    static final int MAX_VALUE = 100;
    private static final int MAX_NAME = 60;

    private final EmergencyAlerts alerts;

    public SuperAdminChangeAlert(EmergencyAlerts alerts) {
        this.alerts = alerts;
    }

    @EventListener
    public void onSetting(SuperAdminSettingChangedEvent event) {
        var definition = event.definition();
        var name = cut(definition.title(), MAX_NAME) + " (" + definition.key() + ")";
        changed(definition.isSecret() ? name + ": 바뀜(비밀값이라 내용은 보내지 않음)"
                : name + ": " + shown(event.before()) + " → " + shown(event.after()));
    }

    /** Adds {@code what} to the alert of the running transaction. */
    void changed(String what) {
        TransactionSynchronizationManager.getSynchronizations().stream()
                .filter(Pending.class::isInstance).map(Pending.class::cast).findFirst()
                .orElseGet(() -> {
                    var started = new Pending(actor(), alerts.receivers(SecurityAlert.ID));
                    TransactionSynchronizationManager.registerSynchronization(started);
                    return started;
                }).lines.add(what);
    }

    private static String actor() {
        var signedIn = SecurityContextHolder.getContext().getAuthentication();
        return signedIn == null ? "알 수 없음" : signedIn.getName();
    }

    /** A value on one line, and short. */
    private static String shown(String value) {
        var line = value == null ? "" : value.replaceAll("\\s+", " ").strip();
        return line.isEmpty() ? "(빈 값)" : cut(line, MAX_VALUE);
    }

    private static String cut(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max) + "…";
    }

    private final class Pending implements TransactionSynchronization {

        private final String actor;
        private final EmergencyAlerts.Receivers before;
        private final List<String> lines = new ArrayList<>();

        private Pending(String actor, EmergencyAlerts.Receivers before) {
            this.actor = actor;
            this.before = before;
        }

        @Override
        public void afterCommit() {
            var text = new StringBuilder("관리자 " + actor + " 계정이 최고 관리자만 바꿀 수 있는 것을 바꿨습니다.");
            lines.stream().limit(MAX_LINES).forEach(line -> text.append("\n- ").append(line));
            if (lines.size() > MAX_LINES) {
                text.append("\n- 그 밖에 ").append(lines.size() - MAX_LINES).append("개");
            }
            text.append("\n본인이 한 일이 아니면 계정을 빼앗긴 것일 수 있으니, 바뀐 것을 되돌리고 그 관리자의 비밀번호를 바꾸세요.");
            alerts.send(before, "SUPER_ADMIN_CHANGE:" + UUID.randomUUID(), "중요한 설정 바뀜 (" + actor + ")", text.toString());
        }
    }
}
