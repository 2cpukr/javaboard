package com.javaboard.service.emergency;

/**
 * A kind of emergency alert that Telegram recipients may choose on the 긴급 알림 screen. A new kind is a new bean of this
 * type that calls {@link EmergencyAlerts#send} when its event happens; the screen and the recipients' choices pick it up
 * without other changes. Ids are stored with the recipients, so keep them.
 */
public interface EmergencyAlertKind {

    /** Stored with the recipients who chose it (letters, digits and {@code _}, at most 40). */
    String id();

    /** Its name on the screen. */
    String label();

    /** One sentence on when it is sent. */
    String description();

    /** Its place on the screen, smallest first. */
    default int order() {
        return 0;
    }
}
