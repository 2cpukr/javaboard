package com.javaboard.service.storage;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * How a JPEG stores its picture. A baseline JPEG with every colour in one scan (cameras, phones) is decoded a few rows
 * at a time; a progressive one, or one with a scan for each colour, comes in several passes over the whole picture, so
 * the decoder keeps all of it in memory whatever size is asked for.
 */
final class JpegScans {

    private static final int SOI = 0xD8;
    private static final int SOS = 0xDA;
    private static final int EOI = 0xD9;
    private static final int BASELINE = 0xC0;
    private static final int EXTENDED = 0xC1;

    private JpegScans() {
    }

    /** Whether the file is a JPEG the decoder keeps whole in memory; false for any other file. */
    static boolean readWhole(Path path) throws IOException {
        try (var in = new DataInputStream(new BufferedInputStream(Files.newInputStream(path)))) {
            return in.read() == 0xFF && in.read() == SOI && severalPasses(in);
        }
    }

    /** Reads the segments up to the first scan; a JPEG that ends or breaks off before it counts as read whole. */
    private static boolean severalPasses(DataInputStream in) throws IOException {
        int colours = 0;
        while (true) {
            int marker = nextMarker(in);
            if (marker < 0 || marker == EOI) {
                return true;
            }
            if (marker == 0x01 || marker >= 0xD0 && marker <= SOI) {
                continue; // markers without a length
            }
            int length = in.read() << 8 | in.read();
            if (length < 2) {
                return true;
            }
            int read = 0;
            if (frame(marker)) {
                if (marker != BASELINE && marker != EXTENDED || length < 8) {
                    return true;
                }
                in.skipNBytes(5); // precision, height, width
                colours = in.read();
                read = 6;
            } else if (marker == SOS) {
                return in.read() < colours || colours == 0;
            }
            if (!skip(in, length - 2 - read)) {
                return true;
            }
        }
    }

    /** A start of frame: C0 to CF but the tables among them (C4 Huffman, C8 reserved, CC arithmetic). */
    private static boolean frame(int marker) {
        return marker >= 0xC0 && marker <= 0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC;
    }

    private static int nextMarker(InputStream in) throws IOException {
        int value = in.read();
        while (value >= 0 && value != 0xFF) {
            value = in.read();
        }
        while (value == 0xFF) {
            value = in.read();
        }
        return value;
    }

    private static boolean skip(InputStream in, int bytes) throws IOException {
        return in.readNBytes(bytes).length == bytes;
    }
}
