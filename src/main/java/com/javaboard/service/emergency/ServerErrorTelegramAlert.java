package com.javaboard.service.emergency;

import com.javaboard.service.errorlog.ServerErrorAlerts;
import com.javaboard.service.system.AdminAlertRaised;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * 서버 오류: a request ended in a server error (5xx). Sent for each {@link ServerErrorAlerts#KIND} admin alert raise,
 * which happens at most once per ten minutes for the same error; the ten-minute dedupe key also keeps several servers
 * from sending the same error twice in that time.
 */
@Component
public class ServerErrorTelegramAlert implements EmergencyAlertKind {

    public static final String ID = "SERVER_ERROR";
    static final long BUCKET_SECONDS = 600;

    private final EmergencyAlerts alerts;

    public ServerErrorTelegramAlert(EmergencyAlerts alerts) {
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
        return "요청이 서버 오류(500)로 끝났을 때. 같은 오류는 10분에 한 번만 보냅니다.";
    }

    @Override
    public int order() {
        return 15;
    }

    @EventListener
    public void onRaised(AdminAlertRaised raised) {
        if (ServerErrorAlerts.KIND.equals(raised.kind())) {
            alerts.send(ID, "server-error:" + raised.id() + ":" + Instant.now().getEpochSecond() / BUCKET_SECONDS,
                    raised.title(), raised.message());
        }
    }
}
