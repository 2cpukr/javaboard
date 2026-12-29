package com.javaboard.service.outbox;

/**
 * Sends one kind of {@link OutboxQueue} message (mail, app push). A new kind is a new bean, with a line of its own: a
 * long line of one kind never holds up another.
 */
public interface OutboxHandler {

    /** The name its messages carry (at most 16 characters). */
    String kind();

    /** How many of its messages may be on the way at once; 1 sends them one after another. */
    default int atOnce() {
        return 1;
    }

    /**
     * Sends one message. Returning means done (sent, or nothing left to send); throwing means try again later (the
     * other server did not answer or failed).
     */
    void send(String payload);

    /** What an administrator should look at once the queue gave a message up (the end of the alert's text). */
    default String advice() {
        return "메일·푸시 서버 설정과 앱 로그를 확인하세요.";
    }

    /** The queue gave the message up after its last failed try (nothing by default). */
    default void dropped(String payload) {
    }
}
