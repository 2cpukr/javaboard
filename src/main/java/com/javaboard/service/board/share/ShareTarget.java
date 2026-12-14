package com.javaboard.service.board.share;

/**
 * One way to share a post from its page. The website offers only URL copy (user's decision: no SNS or phone share sheet
 * on the web; SNS sharing may come in the app). A new way is one more Spring bean implementing this,
 * plus, when it needs one, a script under {@code /site-ui/share/} that registers its handler with
 * {@code window.javaboardShare.register(key, handler)} (site-ui/share.js); the post page shows every enabled target in
 * {@link #order()}. Scripts are this site's own files (no external SDK, Content-Security-Policy unchanged).
 */
public interface ShareTarget {

    /** Short id, also the button's {@code data-share} value and the script handler's key (e.g. {@code url}). */
    String key();

    /** The button's label. */
    String label();

    /** Smaller first. */
    int order();

    /** Whether the button shows now (e.g. only once a setting it needs is set). */
    default boolean enabled() {
        return true;
    }

    /** The target's own script (a static path such as {@code /site-ui/share/<key>.js}), or null when share.js handles it. */
    default String script() {
        return null;
    }
}
