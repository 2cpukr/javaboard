package com.javaboard.dto.decoration;

/** The pictures a site page draws now ({@code fragments/decoration}): where each is, {@code null} for none. */
public record ShownDecoration(String top, String topPhone, String left, String right) {

    public boolean sides() {
        return left != null || right != null;
    }
}
