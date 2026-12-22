package com.javaboard.service.emergency;

import com.javaboard.service.system.AdminAlertRaised;
import com.javaboard.service.system.AdminAlerts;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * 정기 작업 실패: a scheduled job failed or did not run when due ({@link AdminAlerts#JOB_FAILED},
 * {@link AdminAlerts#JOB_MISSED}). Sent as the admin alert says it is news ({@link AdminAlertRaised#tell}).
 */
@Component
public class JobFailureAlert implements EmergencyAlertKind {

    public static final String ID = "JOB_FAILED";
    private static final Set<String> ALERT_KINDS = Set.of(AdminAlerts.JOB_FAILED, AdminAlerts.JOB_MISSED);

    private final EmergencyAlerts alerts;

    public JobFailureAlert(EmergencyAlerts alerts) {
        this.alerts = alerts;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String label() {
        return "정기 작업 실패";
    }

    @Override
    public String description() {
        return "정기 작업이 실패하거나 제때 돌지 않았을 때. " + AdminAlertRaised.REPEATS;
    }

    @Override
    public int order() {
        return 10;
    }

    @EventListener
    public void onRaised(AdminAlertRaised raised) {
        if (raised.tell() && ALERT_KINDS.contains(raised.kind())) {
            alerts.send(ID, raised.dedupeKey(), raised.title(), raised.message());
        }
    }
}
