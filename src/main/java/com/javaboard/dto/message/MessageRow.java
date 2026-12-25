package com.javaboard.dto.message;

/**
 * One line of a box: the other member's name ("탈퇴한 회원" once gone), title, when it was sent, and when the receiver
 * read it ({@code null} while unread); whether the viewer received it (otherwise sent it) and keeps it.
 * {@code fromSite}: the site sent it ({@code counterpart} is the site's name). {@code photos}: photos came with it.
 */
public record MessageRow(Long id, String counterpart, String title, String sentAt, String readAt, boolean received,
                         boolean kept, boolean fromSite, boolean photos) {

    public boolean read() {
        return readAt != null;
    }
}
