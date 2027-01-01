package com.javaboard.service.emergency;

import com.javaboard.service.errorlog.ServerErrorAlerts;
import com.javaboard.service.system.AdminAlertRaised;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 서버 오류: a request ended in a server error (5xx). Sent as the {@link ServerErrorAlerts#KIND} admin alert says it
 * is news ({@link AdminAlertRaised#tell}), so an error that goes on does not use up the mails the site may send a day.
 */
@Component
public class ServerErrorAlert implements EmergencyAlertKind {

    public static final String ID = "SERVER_ERROR";

    private final EmergencyAlerts alerts;

    public ServerErrorAlert(EmergencyAlerts alerts) {
        this.alerts = alerts;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String label() {
        return "서버 오류";
    }

    @Override
    public String description() {
        return "요청이 서버 오류(500)로 끝났을 때. " + AdminAlertRaised.REPEATS;
    }

    @Override
    public int order() {
        return 15;
    }

    @EventListener
    public void onRaised(AdminAlertRaised raised) {
        if (raised.tell() && ServerErrorAlerts.KIND.equals(raised.kind())) {
            alerts.send(ID, raised.dedupeKey(), raised.title(), raised.message());
        }
    }
}
