package com.javaboard.dto.decoration;

/** The pictures a site page draws now ({@code fragments/decoration}): where each is, {@code null} for none. */
public record ShownDecoration(String top, String topPhone, Side left, Side right) {

    /** One beside the content: {@code down} from the header and {@code across} from the content's edge, {@code null} for by itself. */
    public record Side(String url, Integer down, Integer across) {

        public boolean placed() {
            return down != null || across != null;
        }
    }

    public boolean sides() {
        return left != null || right != null;
    }

    /** Whether site-ui/decoration.js has something to place. */
    public boolean moves() {
        return top != null || left != null && left.placed() || right != null && right.placed();
    }
}
