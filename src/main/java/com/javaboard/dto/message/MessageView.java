package com.javaboard.dto.message;

/**
 * One opened message as its viewer sees it: from the inbox ({@code received}: the sender is the counterpart) or the
 * sent box. {@code counterpartNickname} is {@code null} once that member is gone, so there is nobody to answer or block.
 * {@code toSelf}: a message the viewer sent to themselves (it can be answered like any other, but not blocked).
 * {@code mailingUrl}: a site mailing's own page (formatted body, unsubscribe), shown to its receiver; otherwise {@code null}.
 * {@code kept}: the viewer keeps it past the retention period.
 */
public record MessageView(Long id, MessageBox box, String counterpart, String counterpartNickname, String title,
                          String content, String sentAt, String readAt, boolean counterpartBlocked, boolean toSelf,
                          String mailingUrl, boolean kept) {

    public boolean received() {
        return box == MessageBox.INBOX;
    }

    public boolean canAnswer() {
        return received() && counterpartNickname != null && !counterpartBlocked;
    }
}
