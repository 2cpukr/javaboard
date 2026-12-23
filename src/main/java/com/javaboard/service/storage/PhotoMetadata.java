package com.javaboard.service.storage;

import com.javaboard.domain.common.ImageType;
import com.javaboard.exception.BusinessException;
import org.springframework.http.HttpStatus;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.zip.CRC32;

/**
 * Takes what a photo says about its writer out of an uploaded picture: only the orientation stays, so it still shows the
 * right way up (review 04 S09). Gone are the place it was taken (EXIF GPS), the camera, its serial number and owner,
 * the dates and the small preview in the EXIF data, and the XMP, IPTC, comment and text parts that may repeat them.
 * JPEG keeps its JFIF, colour profile ({@code ICC_PROFILE}) and Adobe segments and loses everything after its end
 * (extra pictures some phones append, each with its own EXIF); PNG loses its {@code tEXt}/{@code zTXt}/{@code iTXt}
 * chunks and keeps an {@code eXIf} with the orientation only; WebP the same with {@code EXIF} and {@code XMP }. The
 * picture data itself is not touched (no re-encoding). GIF carries no EXIF and only loses what follows its end (its
 * trailer), like JPEG, so nothing can ride along behind the picture.
 * <p>
 * A file whose structure it cannot follow is refused ({@link #UNREADABLE}): it is never stored with its metadata
 * unchecked. Unreadable EXIF inside a readable file only loses the orientation.
 */
public final class PhotoMetadata {

    static final String UNREADABLE = "사진 파일의 구조를 읽을 수 없어 올릴 수 없습니다. 다른 프로그램으로 다시 저장해 올려 주세요.";
    private static final byte[] EXIF = "Exif\0\0".getBytes(StandardCharsets.ISO_8859_1);
    private static final byte[] JFIF = "JFIF\0".getBytes(StandardCharsets.ISO_8859_1);
    private static final byte[] ICC = "ICC_PROFILE\0".getBytes(StandardCharsets.ISO_8859_1);
    private static final byte[] ADOBE = "Adobe".getBytes(StandardCharsets.ISO_8859_1);
    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final int ORIENTATION_TAG = 0x0112;
    private static final int SHORT = 3;

    private PhotoMetadata() {
    }

    /** Thrown for a picture whose structure cannot be followed; the upload is refused with {@link #UNREADABLE}. */
    static final class Unreadable extends RuntimeException {
        Unreadable() {
            super(null, null, false, false);
        }
    }

    /** Leaves only the orientation in the picture file, rewriting it only when something was removed. */
    public static void strip(Path file, ImageType type) throws IOException {
        if (type == null) {
            return;
        }
        var bytes = Files.readAllBytes(file);
        byte[] result;
        try {
            result = strip(bytes, type);
        } catch (Unreadable | IndexOutOfBoundsException e) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, UNREADABLE);
        }
        if (result != bytes) {
            Files.write(file, result);
        }
    }

    /** The picture with only its orientation; the same array when there was nothing to remove. */
    static byte[] strip(byte[] bytes, ImageType type) {
        var result = switch (type) {
            case JPEG -> jpeg(bytes);
            case PNG -> png(bytes);
            case WEBP -> webp(bytes);
            case GIF -> gif(bytes);
        };
        return Arrays.equals(result, bytes) ? bytes : result;
    }

    /** The GIF up to its trailer: header, colour table, then extension and image blocks until {@code 0x3B}. */
    private static byte[] gif(byte[] in) {
        if (in.length < 13) {
            throw new Unreadable();
        }
        int at = 13;
        int flags = in[10] & 0xFF;
        if ((flags & 0x80) != 0) {
            at += 3 << ((flags & 0x07) + 1);
        }
        while (true) {
            int block = in[at] & 0xFF;
            if (block == 0x3B) {
                return at + 1 == in.length ? in : Arrays.copyOf(in, at + 1);
            } else if (block == 0x21) {
                at = gifSubBlocks(in, at + 2);
            } else if (block == 0x2C) {
                int local = in[at + 9] & 0xFF;
                at += 10;
                if ((local & 0x80) != 0) {
                    at += 3 << ((local & 0x07) + 1);
                }
                at = gifSubBlocks(in, at + 1);
            } else {
                throw new Unreadable();
            }
        }
    }

    /** Where the data sub-blocks starting at {@code at} end (after their empty block). */
    private static int gifSubBlocks(byte[] in, int at) {
        while (true) {
            int size = in[at] & 0xFF;
            at += 1 + size;
            if (size == 0) {
                return at;
            }
        }
    }

    private static byte[] jpeg(byte[] in) {
        if (in.length < 4 || (in[0] & 0xFF) != 0xFF || (in[1] & 0xFF) != 0xD8) {
            throw new Unreadable();
        }
        var out = new ByteArrayOutputStream(in.length);
        out.write(in, 0, 2);
        int pos = 2;
        while (true) {
            if (pos + 2 > in.length || (in[pos] & 0xFF) != 0xFF) {
                throw new Unreadable();
            }
            int marker = in[pos + 1] & 0xFF;
            if (marker == 0xFF) {
                pos++;
                continue;
            }
            if (marker == 0xD9) {
                out.write(in, pos, 2);
                return out.toByteArray();
            }
            if (marker == 0x01 || marker >= 0xD0 && marker <= 0xD7) {
                out.write(in, pos, 2);
                pos += 2;
                continue;
            }
            if (pos + 4 > in.length) {
                throw new Unreadable();
            }
            int length = u16(in, pos + 2, false);
            int end = pos + 2 + length;
            if (length < 2 || end > in.length) {
                throw new Unreadable();
            }
            int payload = pos + 4;
            if (marker == 0xDA) {
                // The scan: entropy-coded data up to the next marker (FF not followed by 00 or a restart marker).
                out.write(in, pos, end - pos);
                int next = end;
                while (next + 1 < in.length) {
                    if ((in[next] & 0xFF) == 0xFF) {
                        int following = in[next + 1] & 0xFF;
                        if (following != 0x00 && !(following >= 0xD0 && following <= 0xD7) && following != 0xFF) {
                            break;
                        }
                    }
                    next++;
                }
                if (next + 1 >= in.length) {
                    // A cut-off file: keep its data, there is nothing after it.
                    out.write(in, end, in.length - end);
                    return out.toByteArray();
                }
                out.write(in, end, next - end);
                pos = next;
                continue;
            }
            if (marker == 0xE1 && startsWith(in, payload, EXIF)) {
                var tiff = orientationOnly(in, payload + EXIF.length, end);
                if (tiff != null) {
                    var body = new ByteArrayOutputStream();
                    body.writeBytes(EXIF);
                    body.writeBytes(tiff);
                    writeSegment(out, 0xE1, body.toByteArray());
                }
            } else if (marker == 0xE0 && startsWith(in, payload, JFIF)
                    || marker == 0xE2 && startsWith(in, payload, ICC)
                    || marker == 0xEE && startsWith(in, payload, ADOBE)
                    || marker < 0xE0 || marker > 0xEF && marker != 0xFE) {
                out.write(in, pos, end - pos);
            }
            // Any other application segment (EXIF without orientation, XMP, IPTC, MPF, maker data) and comments go.
            pos = end;
        }
    }

    private static void writeSegment(ByteArrayOutputStream out, int marker, byte[] body) {
        out.write(0xFF);
        out.write(marker);
        out.write((body.length + 2) >> 8);
        out.write((body.length + 2) & 0xFF);
        out.writeBytes(body);
    }

    private static byte[] png(byte[] in) {
        if (!startsWith(in, 0, PNG_SIGNATURE)) {
            throw new Unreadable();
        }
        var out = new ByteArrayOutputStream(in.length);
        out.write(in, 0, 8);
        int pos = 8;
        while (pos + 12 <= in.length) {
            long length = u32(in, pos, false);
            long end = pos + 12 + length;
            if (end > in.length) {
                throw new Unreadable();
            }
            var type = new String(in, pos + 4, 4, StandardCharsets.ISO_8859_1);
            switch (type) {
                case "tEXt", "zTXt", "iTXt" -> {
                }
                case "eXIf" -> {
                    var tiff = orientationOnly(in, pos + 8, pos + 8 + (int) length);
                    if (tiff != null) {
                        writePngChunk(out, "eXIf", tiff);
                    }
                }
                default -> out.write(in, pos, (int) end - pos);
            }
            pos = (int) end;
            if (type.equals("IEND")) {
                return out.toByteArray();
            }
        }
        if (pos != in.length) {
            throw new Unreadable();
        }
        return out.toByteArray();
    }

    private static void writePngChunk(ByteArrayOutputStream out, String type, byte[] data) {
        var chunk = new byte[12 + data.length];
        put32(chunk, 0, data.length, false);
        System.arraycopy(type.getBytes(StandardCharsets.ISO_8859_1), 0, chunk, 4, 4);
        System.arraycopy(data, 0, chunk, 8, data.length);
        var crc = new CRC32();
        crc.update(chunk, 4, 4 + data.length);
        put32(chunk, 8 + data.length, crc.getValue(), false);
        out.writeBytes(chunk);
    }

    private static byte[] webp(byte[] in) {
        if (in.length < 12 || !startsWith(in, 0, "RIFF".getBytes(StandardCharsets.ISO_8859_1))
                || !startsWith(in, 8, "WEBP".getBytes(StandardCharsets.ISO_8859_1))) {
            throw new Unreadable();
        }
        var out = new ByteArrayOutputStream(in.length);
        out.write(in, 0, 12);
        boolean exifKept = false;
        int pos = 12;
        while (pos + 8 <= in.length) {
            long size = u32(in, pos + 4, true);
            if (pos + 8 + size > in.length) {
                throw new Unreadable();
            }
            int end = (int) Math.min(pos + 8 + size + (size & 1), in.length);
            var fourcc = new String(in, pos, 4, StandardCharsets.ISO_8859_1);
            if (fourcc.equals("EXIF")) {
                int tiffStart = startsWith(in, pos + 8, EXIF) ? pos + 8 + EXIF.length : pos + 8;
                var tiff = orientationOnly(in, tiffStart, pos + 8 + (int) size);
                if (tiff != null) {
                    var chunk = new byte[8 + tiff.length + (tiff.length & 1)];
                    System.arraycopy(in, pos, chunk, 0, 4);
                    put32(chunk, 4, tiff.length, true);
                    System.arraycopy(tiff, 0, chunk, 8, tiff.length);
                    out.writeBytes(chunk);
                    exifKept = true;
                }
            } else if (!fourcc.equals("XMP ")) {
                out.write(in, pos, end - pos);
            }
            pos = end;
        }
        if (pos != in.length) {
            throw new Unreadable();
        }
        var result = out.toByteArray();
        put32(result, 4, result.length - 8L, true);
        if (result.length > 21 && new String(result, 12, 4, StandardCharsets.ISO_8859_1).equals("VP8X")) {
            result[20] &= (byte) ~0x0C;
            if (exifKept) {
                result[20] |= 0x08;
            }
        }
        return result;
    }

    /**
     * New TIFF data holding only the orientation of the TIFF data at {@code start} (up to {@code end}); null when it
     * has none, says the picture is upright, or cannot be read.
     */
    static byte[] orientationOnly(byte[] data, int start, int end) {
        int value = orientation(data, start, end);
        return value == 1 ? null : orientationTiff(value);
    }

    /** The orientation (1 to 8) of the TIFF data at {@code start} (up to {@code end}); 1, upright, when it says none. */
    static int orientation(byte[] data, int start, int end) {
        if (start < 0 || end > data.length || end - start < 8) {
            return 1;
        }
        boolean little;
        if (data[start] == 'I' && data[start + 1] == 'I') {
            little = true;
        } else if (data[start] == 'M' && data[start + 1] == 'M') {
            little = false;
        } else {
            return 1;
        }
        if (u16(data, start + 2, little) != 42) {
            return 1;
        }
        long ifd0 = u32(data, start + 4, little);
        if (!within(start, end, ifd0, 2)) {
            return 1;
        }
        int at = start + (int) ifd0;
        int count = u16(data, at, little);
        for (int i = 0; i < count && within(start, end, ifd0 + 2 + 12L * i, 12); i++) {
            int entry = at + 2 + 12 * i;
            if (u16(data, entry, little) == ORIENTATION_TAG && u16(data, entry + 2, little) == SHORT
                    && u32(data, entry + 4, little) == 1) {
                int value = u16(data, entry + 8, little);
                return value >= 2 && value <= 8 ? value : 1;
            }
        }
        return 1;
    }

    /** Big-endian TIFF data with one directory holding one entry: the orientation. */
    private static byte[] orientationTiff(int value) {
        var tiff = new byte[26];
        tiff[0] = 'M';
        tiff[1] = 'M';
        tiff[3] = 42;
        tiff[7] = 8;
        tiff[9] = 1;
        tiff[10] = (byte) (ORIENTATION_TAG >> 8);
        tiff[11] = (byte) ORIENTATION_TAG;
        tiff[13] = SHORT;
        tiff[17] = 1;
        tiff[18] = (byte) (value >> 8);
        tiff[19] = (byte) value;
        return tiff;
    }

    private static boolean within(int start, int end, long offset, long length) {
        return offset >= 0 && length >= 0 && start + offset + length <= end;
    }

    private static boolean startsWith(byte[] data, int at, byte[] prefix) {
        return at >= 0 && at + prefix.length <= data.length
                && Arrays.equals(data, at, at + prefix.length, prefix, 0, prefix.length);
    }

    private static int u16(byte[] data, int at, boolean little) {
        int a = data[at] & 0xFF;
        int b = data[at + 1] & 0xFF;
        return little ? a | b << 8 : a << 8 | b;
    }

    private static long u32(byte[] data, int at, boolean little) {
        long value = 0;
        for (int i = 0; i < 4; i++) {
            int b = data[at + (little ? 3 - i : i)] & 0xFF;
            value = value << 8 | b;
        }
        return value;
    }

    private static void put32(byte[] data, int at, long value, boolean little) {
        for (int i = 0; i < 4; i++) {
            data[at + (little ? i : 3 - i)] = (byte) (value >> 8 * i);
        }
    }
}
