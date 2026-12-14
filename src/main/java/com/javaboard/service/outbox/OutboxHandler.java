package com.javaboard.service.outbox;

/**
 * Sends one kind of {@link OutboxQueue} message (mail, app push). A new kind is a new bean.
 */
public interface OutboxHandler {

    /** The name its messages carry (at most 16 characters). */
    String kind();

    /**
     * Sends one message. Returning means done (sent, or nothing left to send); throwing means try again later (the
     * other server did not answer or failed).
     */
    void send(String payload);
}
