package com.javaboard.service.emergency;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.time.Instant;

/**
 * 서버 시작: the server started. A start nobody asked for (a crash and systemd's restart, the machine rebooted) shows
 * up this way; a server that is down cannot tell anyone, which an outside uptime watcher covers (INSTALL 8.6).
 */
@Component
public class ServerStartAlert implements EmergencyAlertKind {

    public static final String ID = "SERVER_START";

    private final EmergencyAlerts alerts;

    public ServerStartAlert(EmergencyAlerts alerts) {
        this.alerts = alerts;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String label() {
        return "서버 시작";
    }

    @Override
    public String description() {
        return "서버가 켜질 때마다. 직접 재시작하지 않았는데 오면 서버가 죽었다 다시 켜진 것입니다.";
    }

    @Override
    public int order() {
        return 5;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        var host = host();
        alerts.send(ID, "server-start:" + host + ":" + Instant.now().toEpochMilli(), "서버 시작 (" + host + ")",
                "직접 재시작하지 않았다면 앱 로그(journalctl -u javaboard)에서 멈춘 이유를 확인하세요.");
    }

    private static String host() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            return "?";
        }
    }
}
