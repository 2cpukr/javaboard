package com.javaboard.service.emergency;

import com.javaboard.service.outbox.OutboxQueue;
import com.javaboard.service.system.AdminAlertRaised;
import com.javaboard.service.system.DiskSpaceCheck;
import com.javaboard.service.system.FileCleanupGuard;
import com.javaboard.service.system.UrgentNotice;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * 운영 경고: the server is running short of something it needs: mails or pushes given up ({@link OutboxQueue}), a disk
 * nearly full ({@link DiskSpaceCheck}), the database in trouble ({@link UrgentNotice}, sent without it), or a
 * cleanup of uploaded files stopped because too many would go ({@link FileCleanupGuard}). Sent when the admin alert opens; repeats before an administrator confirms it are not sent again.
 */
@Component
public class OperationsAlert implements EmergencyAlertKind {

    public static final String ID = "OPERATIONS";
    private static final Set<String> ALERT_KINDS = Set.of(OutboxQueue.DROPPED_ALERT, DiskSpaceCheck.KIND,
            FileCleanupGuard.KIND);

    private final EmergencyAlerts alerts;

    public OperationsAlert(EmergencyAlerts alerts) {
        this.alerts = alerts;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String label() {
        return "운영 경고";
    }

    @Override
    public String description() {
        return "메일·푸시를 계속 못 보낼 때, 디스크가 거의 찼을 때, DB가 답하지 않거나 쓰기를 받지 않거나 연결이 모자랄 때(끝났을 때도), 파일 청소가 멈췄을 때. 시스템 상태에서 확인하기 전까지 같은 일은 다시 보내지 않습니다.";
    }

    @Override
    public int order() {
        return 17;
    }

    @EventListener
    public void onRaised(AdminAlertRaised raised) {
        if (raised.first() && ALERT_KINDS.contains(raised.kind())) {
            alerts.send(ID, "admin-alert:" + raised.id(), raised.title(), raised.message());
        }
    }

    @EventListener
    public void onUrgent(UrgentNotice notice) {
        alerts.sendWithoutDatabase(ID, notice.title(), notice.message());
    }
}
