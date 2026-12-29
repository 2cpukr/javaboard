package com.javaboard.config;

import java.time.Duration;

/**
 * Tells a site that is short of database connections from one that ran out for a moment. It is pressed once some thread
 * has been waiting for a connection at every moment of {@link #SETTLE}, and stays so until {@link #HOLD} after the last
 * such moment: what is done about it takes the load off, and without the hold it would be undone at once and the load
 * would be back. Times are {@link System#nanoTime()}. No timer and no query: the threads that take connections tell.
 */
final class ConnectionPressure {

    /** A pool full for less than this happens on any busy site. */
    static final Duration SETTLE = Duration.ofSeconds(2);
    static final Duration HOLD = Duration.ofSeconds(30);

    private boolean waiting;
    private long since;
    private boolean pressed;
    private boolean everPressed;
    private long last;

    /** A thread found no connection and waits for one. */
    synchronized void waiting(long now) {
        if (!waiting) {
            waiting = true;
            since = now;
        }
        look(now);
    }

    /** The last thread that waited waits no more. */
    synchronized void over(long now) {
        look(now);
        waiting = false;
    }

    synchronized boolean pressed(long now) {
        look(now);
        return pressed;
    }

    /** Whether it was pressed at some moment of the last {@code lately}. */
    synchronized boolean pressedWithin(Duration lately, long now) {
        look(now);
        return everPressed && now - last < lately.toNanos();
    }

    private void look(long now) {
        if (waiting && now - since >= SETTLE.toNanos()) {
            pressed = true;
            everPressed = true;
            last = now;
        } else if (pressed && now - last >= HOLD.toNanos()) {
            pressed = false;
        }
    }
}
