package com.javaboard.service.member.icon;

import java.awt.image.BufferedImage;
import java.util.function.IntPredicate;

/**
 * Cuts off the edges of a picture that show nothing: transparent ones, then white ones around a picture on a white
 * ground (all four corners white). A coloured ground is part of the picture and stays, and so do white letters on a
 * transparent one. Cutting what was cut gives the same picture.
 */
final class BlankMargin {

    /** Fainter than this shows nothing. */
    private static final int LEAST_ALPHA = 16;
    /** From here on in every colour it is white: a JPEG's white is not all 255. */
    private static final int LEAST_WHITE = 245;

    private BlankMargin() {
    }

    /** The picture without them; the very same picture when it has none or shows nothing at all. */
    static BufferedImage cut(BufferedImage picture) {
        var shown = cut(picture, BlankMargin::clear);
        int right = shown.getWidth() - 1;
        int bottom = shown.getHeight() - 1;
        boolean onWhite = white(shown.getRGB(0, 0)) && white(shown.getRGB(right, 0))
                && white(shown.getRGB(0, bottom)) && white(shown.getRGB(right, bottom));
        return onWhite ? cut(shown, pixel -> clear(pixel) || white(pixel)) : shown;
    }

    private static BufferedImage cut(BufferedImage picture, IntPredicate blank) {
        int left = picture.getWidth();
        int top = picture.getHeight();
        int right = -1;
        int bottom = -1;
        for (int y = 0; y < picture.getHeight(); y++) {
            for (int x = 0; x < picture.getWidth(); x++) {
                if (!blank.test(picture.getRGB(x, y))) {
                    left = Math.min(left, x);
                    right = Math.max(right, x);
                    top = Math.min(top, y);
                    bottom = y;
                }
            }
        }
        int width = right - left + 1;
        int height = bottom - top + 1;
        if (right < 0 || width == picture.getWidth() && height == picture.getHeight()) {
            return picture;
        }
        return picture.getSubimage(left, top, width, height);
    }

    private static boolean clear(int pixel) {
        return pixel >>> 24 < LEAST_ALPHA;
    }

    private static boolean white(int pixel) {
        return !clear(pixel) && (pixel >> 16 & 0xff) >= LEAST_WHITE && (pixel >> 8 & 0xff) >= LEAST_WHITE
                && (pixel & 0xff) >= LEAST_WHITE;
    }
}
