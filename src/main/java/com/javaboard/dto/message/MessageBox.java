package com.javaboard.dto.message;

/**
 * The boxes of a member's messages, with their page address and tab name: received, sent, and the ones the member kept
 * past the retention period (received or sent).
 */
public enum MessageBox {
    INBOX("inbox", "받은 쪽지"),
    SENT("sent", "보낸 쪽지"),
    KEPT("kept", "보관함");

    private final String path;
    private final String label;

    MessageBox(String path, String label) {
        this.path = path;
        this.label = label;
    }

    public String path() { return path; }
    public String label() { return label; }

    /** The box at this page address; the inbox for anything else. */
    public static MessageBox ofPath(String path) {
        for (var box : values()) {
            if (box.path.equals(path)) {
                return box;
            }
        }
        return INBOX;
    }
}
