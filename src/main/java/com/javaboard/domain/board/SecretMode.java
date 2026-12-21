package com.javaboard.domain.board;

/** Whether a board's posts and comments may be secret (V39 {@code boards.secret_mode}). */
public enum SecretMode {
    /** Nobody makes them secret (board managers still may, e.g. to hide a post). */
    OFF("안 씀"),
    /** Authors choose for their own posts and comments. */
    OPTIONAL("작성자 선택"),
    /** Every new post and comment is secret. */
    ALWAYS("항상 비밀글");

    private final String label;

    SecretMode(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** Whether something new is secret when its author asked for {@code requested}. */
    public boolean secret(boolean requested) {
        return this == ALWAYS || (this == OPTIONAL && requested);
    }

    /**
     * Whether a new first post is secret. Notices are for everyone: an always-secret board (1:1 문의) does not lock
     * them, the author may still choose where authors choose.
     */
    public boolean newPost(boolean notice, boolean requested) {
        return notice ? authorChooses() && requested : secret(requested);
    }

    /** Whether an edited post is secret: the author's choice where authors choose, else it stays as it was. */
    public boolean edited(boolean current, boolean requested) {
        return authorChooses() ? requested : current;
    }

    /** Whether a new comment is secret: only on a board everyone's posts are listed on (not 1:1 문의). */
    public boolean newComment(ListScope scope, boolean requested) {
        return scope == ListScope.ALL && secret(requested);
    }

    /** Authors may turn their own posts and comments secret or back. */
    public boolean authorChooses() {
        return this == OPTIONAL;
    }
}
