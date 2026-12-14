package com.javaboard.service.app.push;

import com.javaboard.service.outbox.OutboxHandler;
import org.springframework.stereotype.Component;

/** Sends a push queued by {@link AppPushService} ({@code <notification id>:<member id>}); tried again when every device failed. */
@Component
class PushOutboxHandler implements OutboxHandler {

    static final String KIND = "PUSH";

    private final AppPushService pushes;

    PushOutboxHandler(AppPushService pushes) {
        this.pushes = pushes;
    }

    @Override
    public String kind() {
        return KIND;
    }

    @Override
    public void send(String payload) {
        var parts = payload.split(":", 2);
        if (!pushes.push(Long.valueOf(parts[0]), Long.valueOf(parts[1]))) {
            throw new IllegalStateException("No device could be reached");
        }
    }
}
