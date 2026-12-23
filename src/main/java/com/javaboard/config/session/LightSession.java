package com.javaboard.config.session;

import org.springframework.session.Session;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;

/**
 * A stored session whose last access is noted only now and then. Spring Session sets it on every request, which wrote the
 * session's row for every page a member opened. A time less than {@link #STEP} after the noted one (or a thirtieth of the
 * idle time allowed, when that is shorter) is left out, so a session may end that much earlier than it would have, never
 * later. Everything else goes straight to the session.
 */
final class LightSession<S extends Session> implements Session {

    static final Duration STEP = Duration.ofMinutes(1);
    private static final int STEPS_PER_IDLE_TIME = 30;

    private final S session;

    LightSession(S session) {
        this.session = session;
    }

    S stored() {
        return session;
    }

    @Override
    public void setLastAccessedTime(Instant lastAccessedTime) {
        var noted = session.getLastAccessedTime();
        // An earlier time is no access but a change on purpose.
        if (lastAccessedTime.isBefore(noted) || !lastAccessedTime.isBefore(noted.plus(step()))) {
            session.setLastAccessedTime(lastAccessedTime);
        }
    }

    private Duration step() {
        var idle = session.getMaxInactiveInterval();
        var share = idle.dividedBy(STEPS_PER_IDLE_TIME);
        // Negative: the session never ends.
        return idle.isNegative() || share.compareTo(STEP) > 0 ? STEP : share;
    }

    @Override
    public String getId() {
        return session.getId();
    }

    @Override
    public String changeSessionId() {
        return session.changeSessionId();
    }

    @Override
    public <T> T getAttribute(String attributeName) {
        return session.getAttribute(attributeName);
    }

    @Override
    public Set<String> getAttributeNames() {
        return session.getAttributeNames();
    }

    @Override
    public void setAttribute(String attributeName, Object attributeValue) {
        session.setAttribute(attributeName, attributeValue);
    }

    @Override
    public void removeAttribute(String attributeName) {
        session.removeAttribute(attributeName);
    }

    @Override
    public Instant getCreationTime() {
        return session.getCreationTime();
    }

    @Override
    public Instant getLastAccessedTime() {
        return session.getLastAccessedTime();
    }

    @Override
    public void setMaxInactiveInterval(Duration interval) {
        session.setMaxInactiveInterval(interval);
    }

    @Override
    public Duration getMaxInactiveInterval() {
        return session.getMaxInactiveInterval();
    }

    @Override
    public boolean isExpired() {
        return session.isExpired();
    }
}
