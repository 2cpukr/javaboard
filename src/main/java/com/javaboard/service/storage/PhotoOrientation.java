package com.javaboard.service.storage;

import com.javaboard.domain.common.ImageType;

import javax.imageio.ImageIO;
import javax.imageio.stream.ImageInputStream;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * How a stored photo is turned to be shown: phones write the picture as the sensor sees it and say in its EXIF data how
 * to turn it (1 to 8, {@link PhotoMetadata} keeps it). Browsers do that for the photo itself, but Java's image readers
 * do not and a redrawn copy carries no EXIF data, so whoever decodes a photo draws it {@link #upright}
 * ({@link ImageReaders#readScaled} and {@link UploadedPicture#read} already do). A WebP counts as upright: Chrome shows
 * it as stored whatever its EXIF data says, and its copies have to match.
 *
 * @param mirrored whether it is flipped left to right first
 * @param quarters how many quarter turns clockwise follow
 */
record PhotoOrientation(boolean mirrored, int quarters) {

    static final PhotoOrientation UPRIGHT = new PhotoOrientation(false, 0);
    private static final byte[] EXIF = "Exif\0\0".getBytes(StandardCharsets.ISO_8859_1);
    /** EXIF data of a PNG longer than this is not looked at (a JPEG segment cannot be longer). */
    private static final int MAX_EXIF = 64 * 1024;

    static PhotoOrientation of(Path image) {
        try (var in = ImageIO.createImageInputStream(image.toFile())) {
            return in == null ? UPRIGHT : of(in);
        } catch (IOException unreadable) {
            return UPRIGHT;
        }
    }

    /** Reads only the parts' headers and the EXIF part; upright when there is none or it cannot be read. */
    static PhotoOrientation of(ImageInputStream in) {
        try {
            var head = new byte[ImageType.HEAD_LENGTH];
            in.seek(0);
            in.readFully(head);
            var type = ImageType.of(head).orElse(null);
            var exif = type == null ? null : switch (type) {
                case JPEG -> jpegExif(in);
                case PNG -> pngExif(in);
                case WEBP, GIF -> null;
            };
            return exif == null ? UPRIGHT : of(exif);
        } catch (IOException | IndexOutOfBoundsException unreadable) {
            return UPRIGHT;
        }
    }

    private static PhotoOrientation of(byte[] exif) {
        int start = exif.length > EXIF.length && Arrays.equals(exif, 0, EXIF.length, EXIF, 0, EXIF.length) ? EXIF.length : 0;
        return switch (PhotoMetadata.orientation(exif, start, exif.length)) {
            case 2 -> new PhotoOrientation(true, 0);
            case 3 -> new PhotoOrientation(false, 2);
            case 4 -> new PhotoOrientation(true, 2);
            case 5 -> new PhotoOrientation(true, 3);
            case 6 -> new PhotoOrientation(false, 1);
            case 7 -> new PhotoOrientation(true, 1);
            case 8 -> new PhotoOrientation(false, 3);
            default -> UPRIGHT;
        };
    }

    /** The first EXIF segment before the picture data; null without one. */
    private static byte[] jpegExif(ImageInputStream in) throws IOException {
        in.setByteOrder(ByteOrder.BIG_ENDIAN);
        long at = 2;
        while (true) {
            in.seek(at);
            int marker = in.readUnsignedShort();
            if (marker == 0xFFFF) {
                at++;
                continue;
            }
            if (marker < 0xFF02 || marker == 0xFFD9 || marker == 0xFFDA) {
                return null;
            }
            int length = in.readUnsignedShort();
            if (length < 2) {
                return null;
            }
            if (marker == 0xFFE1 && length > EXIF.length + 2) {
                var body = new byte[length - 2];
                in.readFully(body);
                if (Arrays.equals(body, 0, EXIF.length, EXIF, 0, EXIF.length)) {
                    return body;
                }
            }
            at += 2 + length;
        }
    }

    /** The EXIF chunk of a PNG (each chunk: its length, name, body and a checksum); null without one. */
    private static byte[] pngExif(ImageInputStream in) throws IOException {
        in.setByteOrder(ByteOrder.BIG_ENDIAN);
        var name = new byte[4];
        long at = 8;
        while (true) {
            in.seek(at);
            long length = in.readUnsignedInt();
            in.readFully(name);
            if (new String(name, StandardCharsets.ISO_8859_1).equals("eXIf")) {
                if (length > MAX_EXIF) {
                    return null;
                }
                var body = new byte[(int) length];
                in.readFully(body);
                return body;
            }
            at += 12 + length;
        }
    }

    /** Whether the photo's width is the height it is shown with. */
    boolean sideways() {
        return quarters % 2 == 1;
    }

    /** The decoded picture drawn as it is shown; the same one when it is upright already. */
    BufferedImage upright(BufferedImage picture) {
        if (equals(UPRIGHT)) {
            return picture;
        }
        int width = picture.getWidth();
        int height = picture.getHeight();
        var shown = new BufferedImage(sideways() ? height : width, sideways() ? width : height,
                picture.getColorModel().hasAlpha() ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        var turn = new AffineTransform();
        turn.translate(shown.getWidth() / 2.0, shown.getHeight() / 2.0);
        turn.quadrantRotate(quarters);
        turn.scale(mirrored ? -1 : 1, 1);
        turn.translate(-width / 2.0, -height / 2.0);
        var graphics = shown.createGraphics();
        try {
            graphics.drawImage(picture, turn, null);
        } finally {
            graphics.dispose();
        }
        return shown;
    }
}
