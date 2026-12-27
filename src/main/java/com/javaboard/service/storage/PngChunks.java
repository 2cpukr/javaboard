package com.javaboard.service.storage;

import java.awt.color.CMMException;
import java.awt.color.ColorSpace;
import java.awt.color.ICC_ColorSpace;
import java.awt.color.ICC_Profile;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.InflaterInputStream;

/** What a PNG says about itself before its picture and Java's reader passes over. */
final class PngChunks {

    private static final int SIGNATURE = 8;
    private static final int CHECKSUM = 4;
    /** Larger than any colour profile pictures come with. */
    private static final int MAX_PROFILE_BYTES = 1024 * 1024;

    /** Colours a profile is tried with, and how far off (of 1) nobody sees. */
    private static final float[][] COLOURS = {{0.9f, 0.1f, 0.1f}, {0.1f, 0.9f, 0.1f}, {0.1f, 0.1f, 0.9f}, {0.5f, 0.5f, 0.5f}};
    private static final float UNSEEN = 0.02f;

    private PngChunks() {
    }

    /**
     * Whether drawing the PNG again, as Java reads it, looks the same: not when it moves (an {@code acTL} chunk), and not
     * when its colours are of another colour space than sRGB (an {@code iCCP} chunk), which Java does not convert.
     */
    static boolean drawsTheSame(Path png) throws IOException {
        try (var in = new DataInputStream(new BufferedInputStream(Files.newInputStream(png)))) {
            in.skipNBytes(SIGNATURE);
            while (true) {
                int length = in.readInt();
                var name = new String(in.readNBytes(4), StandardCharsets.US_ASCII);
                if (length < 0 || name.equals("acTL")) {
                    return false;
                }
                if (name.equals("IDAT") || name.equals("IEND")) {
                    return true;
                }
                if (!name.equals("iCCP")) {
                    in.skipNBytes((long) length + CHECKSUM);
                } else if (length > MAX_PROFILE_BYTES || !isSrgb(in.readNBytes(length))) {
                    return false;
                } else {
                    in.skipNBytes(CHECKSUM);
                }
            }
        } catch (EOFException cutShort) {
            return false;
        }
    }

    /** Whether the profile gives the colours sRGB has anyway. The chunk: a name, 0, the method, then the squeezed profile. */
    private static boolean isSrgb(byte[] chunk) {
        int start = 0;
        while (start < chunk.length && chunk[start] != 0) {
            start++;
        }
        if (start + 2 > chunk.length) {
            return false;
        }
        try (var squeezed = new InflaterInputStream(new ByteArrayInputStream(chunk, start + 2, chunk.length - start - 2))) {
            var colours = new ICC_ColorSpace(ICC_Profile.getInstance(squeezed.readNBytes(MAX_PROFILE_BYTES)));
            if (colours.getType() != ColorSpace.TYPE_RGB) {
                return false;
            }
            for (var colour : COLOURS) {
                var shown = colours.toRGB(colour);
                for (int i = 0; i < shown.length; i++) {
                    if (Math.abs(shown[i] - colour[i]) > UNSEEN) {
                        return false;
                    }
                }
            }
            return true;
        } catch (IOException | IllegalArgumentException | CMMException unreadable) {
            return false;
        }
    }
}
