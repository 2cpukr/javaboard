package com.javaboard.domain.board;

/**
 * Whose posts a board lists (V40 {@code boards.list_scope}). With {@link #OWN} (1:1 문의) members see only their own
 * posts and nothing of others' anywhere (list, searches, home page); administrators and board managers see all.
 */
public enum ListScope {
    ALL("모든 글"),
    OWN("본인 글만");

    private final String label;

    ListScope(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** Whether this viewer sees only their own posts. */
    public boolean ownOnly(boolean moderator) {
        return this == OWN && !moderator;
    }
}
