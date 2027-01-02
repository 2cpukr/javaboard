package com.javaboard.service.decoration;

/** Where a decoration's picture hangs, and the largest it is kept: two to three times as large as drawn, for sharp screens. */
public enum DecorationPlace {
    /** Behind the header's logo and links, drawn 1920 wide. */
    TOP(2880, 480),
    /** The same on a phone, as wide as its screen. */
    TOP_PHONE(1170, 360),
    /** Beside the content, drawn up to 200 wide. */
    SIDE(400, 1200);

    final int width;
    final int height;

    DecorationPlace(int width, int height) {
        this.width = width;
        this.height = height;
    }
}
