package com.javaboard.service.attachment;

import com.javaboard.domain.attachment.StoredFile;
import com.javaboard.domain.common.ImageType;
import com.javaboard.service.storage.FileToSend;
import com.javaboard.service.storage.ImageDimensions;
import com.javaboard.service.storage.ImageReaders;
import com.javaboard.service.storage.PhotoMetadata;
import com.javaboard.service.storage.LocalFiles;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Attachment files on the server's disk ({@code javaboard.attachment.upload-dir}, never under the web folders, so no
 * URL reaches them; only the application sends them after checking permissions). Each file gets a random name without
 * extension in a folder named by its first two characters. Images are recognized by their content ({@link ImageType});
 * those wider than the board's width get a smaller copy ({@code <name>-t}), and those wider than {@value #SMALL_WIDTH}
 * pixels a small one ({@code <name>-s}) for picture lists and small screens. Copies are WebP (lossy, transparency kept)
 * where the WebP writer runs, otherwise JPEG, or PNG when transparent. PNG, JPEG
 * and GIF are decoded at about twice the copy's width while reading ({@link ImageReaders#readScaled}), so even a very
 * large photo takes little memory; one that would still take much, such as a very large progressive JPEG, gets no copies.
 * At most {@value #MAX_PIXELS} pixels are gone through, so a tiny file cannot make the server work on an enormous
 * picture; WebP is decoded whole, so at most {@value #MAX_WEBP_PIXELS} pixels. Only
 * {@link ThumbnailSlots} copies are made at once, by {@link ThumbnailQueue} once the upload is saved.
 */
@Component
public class AttachmentStore {

    static final long MAX_PIXELS = 250_000_000L;
    /** The width of the small copy (picture cards, phones). */
    public static final int SMALL_WIDTH = 400;
    private static final float WEBP_QUALITY = 0.8f;
    static final long MAX_WEBP_PIXELS = 16_000_000L;
    private static final Pattern STORED_NAME = Pattern.compile("^[0-9a-f]{32}(-[ts])?$");
    private static final Logger log = LoggerFactory.getLogger(AttachmentStore.class);

    private final Path directory;
    /** Whether copies are written as WebP (false once the WebP writer failed to load on this server). */
    private volatile boolean webp;

    public AttachmentStore(@Value("${javaboard.attachment.upload-dir:./data/attachments}") Path directory) {
        this.directory = directory.toAbsolutePath().normalize();
        // Image readers in the application's own jars (WebP) are found only once Java looks for them there.
        ImageIO.scanForPlugins();
        this.webp = ImageIO.getImageWritersByFormatName("webp").hasNext();
    }

    /** The image type of an upload, by its content; empty for anything else. */
    public static Optional<ImageType> imageType(MultipartFile file) throws IOException {
        try (InputStream in = file.getInputStream()) {
            return ImageType.of(in.readNBytes(ImageType.HEAD_LENGTH));
        }
    }

    /**
     * Writes an upload under a new name. The caller has checked its size and type; {@code originalName} is the cleaned
     * name it is downloaded as. A picture keeps only its orientation ({@link PhotoMetadata}); its smaller copies are made
     * after the upload is saved ({@link ThumbnailQueue#later}), so the save holds no database connection for them.
     */
    public StoredFile store(MultipartFile file, String originalName) throws IOException {
        var name = LocalFiles.randomName();
        var target = path(name);
        LocalFiles.write(file, target);
        try {
            var type = imageType(file).orElse(null);
            // Only the orientation of a photo is kept: no place, camera or owner (web and app uploads alike).
            PhotoMetadata.strip(target, type);
            Dimension size = type == null ? null : ImageDimensions.of(target).orElse(null);
            return new StoredFile(name, originalName, Files.size(target), type,
                    size == null ? null : size.width, size == null ? null : size.height, null);
        } catch (IOException | RuntimeException e) {
            LocalFiles.delete(target);
            throw e;
        }
    }

    /**
     * Whether a stored picture should have a copy for {@code maxWidth} or a small one, and has none yet (just uploaded,
     * see {@link ThumbnailQueue}).
     */
    public boolean wantsCopies(StoredFile file, int maxWidth) {
        if (file.imageType() == null || file.width() == null || file.height() == null
                || !copiable(file.imageType(), file.width(), file.height())) {
            return false;
        }
        return file.width() > maxWidth ? file.thumbnailName() == null
                : file.width() > SMALL_WIDTH && find(small(file.storedName())).isEmpty();
    }

    /** Whether a picture of this type and size may be decoded for a smaller copy. */
    static boolean copiable(ImageType type, int width, int height) {
        long pixels = (long) width * height;
        return pixels <= (type == ImageType.WEBP ? MAX_WEBP_PIXELS : MAX_PIXELS);
    }

    /**
     * Makes the smaller copies of a stored picture (the caller holds a copy slot, {@link ThumbnailSlots}); empty when the
     * picture is gone or cannot be decoded.
     */
    public Optional<Copies> makeCopies(StoredFile file, int maxWidth) {
        return find(file.storedName()).flatMap(source -> makeCopies(source, file.storedName(), maxWidth,
                new Dimension(file.width(), file.height())));
    }

    /** The copies made of a picture: the board-width one's name, null when only the small one was needed. */
    public record Copies(String thumbnailName) {
    }

    /** Where a stored file is; empty for a name the store never gives or a missing file. */
    public Optional<Path> find(String storedName) {
        if (storedName == null || !STORED_NAME.matcher(storedName).matches()) {
            return Optional.empty();
        }
        var path = path(storedName);
        return Files.isRegularFile(path) ? Optional.of(path) : Optional.empty();
    }

    /**
     * A copy of a stored file and its smaller copy under new names, for a copied post (removed again if the
     * transaction rolls back); empty when the file is missing.
     */
    public Optional<StoredFile> duplicate(StoredFile file) throws IOException {
        var source = find(file.storedName());
        if (source.isEmpty()) {
            log.warn("Not copying missing file {}", file.storedName());
            return Optional.empty();
        }
        var name = copy(source.get());
        var small = find(small(file.storedName()));
        if (small.isPresent()) {
            copy(small.get(), small(name));
        }
        var thumbnail = file.thumbnailName() == null ? Optional.<Path>empty() : find(file.thumbnailName());
        // The copy's smaller picture is <name>-t like every other, so the folder cleanup knows whose it is.
        return Optional.of(new StoredFile(name, file.originalName(), file.size(), file.imageType(), file.width(),
                file.height(), thumbnail.isEmpty() ? null : copy(thumbnail.get(), name + "-t")));
    }

    private String copy(Path source) throws IOException {
        return copy(source, LocalFiles.randomName());
    }

    private String copy(Path source, String name) throws IOException {
        var target = path(name);
        Files.createDirectories(target.getParent());
        Files.copy(source, target);
        LocalFiles.deleteOnRollback(target);
        return name;
    }

    /**
     * The stored name a file in the folder belongs to: its own name, or {@code <name>} for its copies {@code <name>-t}
     * and {@code <name>-s}; empty for anything else (a temporary file, a file the site did not write).
     */
    public static Optional<String> ownerOf(String fileName) {
        var matcher = STORED_NAME.matcher(fileName);
        return matcher.matches() ? Optional.of(fileName.substring(0, 32)) : Optional.empty();
    }

    /** Whether the file is an upload left half written ({@link LocalFiles#write}). */
    public static boolean unfinished(String fileName) {
        return fileName.startsWith("upload-") && fileName.endsWith(".part");
    }

    /**
     * Hands over the files last changed before {@code before}, one two-letter folder at a time; nothing when the
     * folder is not there yet.
     */
    public void filesChangedBefore(Instant before, Consumer<List<Path>> eachFolder) throws IOException {
        if (!Files.isDirectory(directory)) {
            return;
        }
        List<Path> folders;
        try (var listed = Files.list(directory)) {
            folders = listed.filter(Files::isDirectory).sorted().toList();
        }
        for (var folder : folders) {
            var old = new ArrayList<Path>();
            try (var files = Files.list(folder)) {
                for (var file : (Iterable<Path>) files::iterator) {
                    if (Files.isRegularFile(file) && Files.getLastModifiedTime(file).toInstant().isBefore(before)) {
                        old.add(file);
                    }
                }
            }
            if (!old.isEmpty()) {
                eachFolder.accept(old);
            }
        }
    }

    /**
     * A stored picture to show inline: its smaller copy when {@code small} (or the picture itself when it has none),
     * else the copy for pages; sent as {@code baseName} with the extension of its content. Empty when the file is gone
     * or is not a picture.
     */
    public Optional<FileToSend> picture(String storedName, String thumbnailName, boolean small, String baseName) {
        var path = small ? findSmall(storedName, thumbnailName) : findShown(storedName, thumbnailName);
        try {
            if (path.isEmpty()) {
                return Optional.empty();
            }
            var file = path.get();
            return imageType(file).map(type -> new FileToSend(file, baseName + "." + type.extension(), type.mediaType()));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    /** The paths of a file and its copies, for deleting them. */
    public Path[] paths(String storedName, String thumbnailName) {
        var small = path(small(storedName));
        return thumbnailName == null ? new Path[] {path(storedName), small}
                : new Path[] {path(storedName), path(thumbnailName), small};
    }

    /**
     * The picture to show at {@value #SMALL_WIDTH} pixels: the small copy, else the board-width copy, else the file
     * (pictures uploaded before small copies, or not wider).
     */
    public Optional<Path> findSmall(String storedName, String thumbnailName) {
        return find(small(storedName)).or(() -> find(thumbnailName)).or(() -> find(storedName));
    }

    /** The picture to show at the board's width: the smaller copy, else the file. */
    public Optional<Path> findShown(String storedName, String thumbnailName) {
        return find(thumbnailName).or(() -> find(storedName));
    }

    private static String small(String storedName) {
        return storedName + "-s";
    }

    /** The image type a stored file starts with (smaller copies are JPEG or PNG). */
    public static Optional<ImageType> imageType(Path path) throws IOException {
        try (InputStream in = Files.newInputStream(path)) {
            return ImageType.of(in.readNBytes(ImageType.HEAD_LENGTH));
        }
    }

    private Path path(String storedName) {
        return directory.resolve(storedName.substring(0, 2)).resolve(storedName);
    }

    /**
     * Writes the copies of a picture from one decoding: {@code <name>-t} at {@code width} when wider, and {@code
     * <name>-s} at {@value #SMALL_WIDTH} when wider than that and the board's width. Empty when it failed (a picture that
     * cannot be decoded is shown as it is).
     */
    private Optional<Copies> makeCopies(Path source, String name, int width, Dimension size) {
        String thumbnail = null;
        try {
            int decodeWidth = Math.min(size.width, Math.max(width, SMALL_WIDTH));
            BufferedImage image = ImageReaders.readScaled(source, decodeWidth).orElse(null);
            if (image == null) {
                log.debug("No smaller copy of an image: it cannot be decoded, or not without much memory");
                return Optional.empty();
            }
            boolean transparent = image.getColorModel().hasAlpha();
            if (size.width > width) {
                thumbnail = writeCopy(image, name + "-t", width, size, transparent);
            }
            if (size.width > SMALL_WIDTH && width > SMALL_WIDTH) {
                writeCopy(image, small(name), SMALL_WIDTH, size, transparent);
            }
            return Optional.of(new Copies(thumbnail));
        } catch (IOException | RuntimeException e) {
            log.warn("Could not make a smaller copy of an image: {}", e.toString());
            LocalFiles.delete(path(name + "-t"), path(small(name)));
            return Optional.empty();
        }
    }

    private String writeCopy(BufferedImage image, String name, int width, Dimension size, boolean transparent)
            throws IOException {
        int height = Math.max(1, (int) Math.round((double) size.height * width / size.width));
        var scaled = scale(image, width, height, transparent);
        var encoded = webp ? encodeWebp(scaled) : Optional.<byte[]>empty();
        // Whole at once under its name: a reader who does not wait for the copies would get a half-written one.
        LocalFiles.write(encoded.isPresent() ? encoded.get() : encode(scaled, transparent ? "png" : "jpg"), path(name));
        return name;
    }

    private static byte[] encode(BufferedImage image, String format) throws IOException {
        var bytes = new ByteArrayOutputStream();
        if (!ImageIO.write(image, format, bytes)) {
            throw new IOException("No image writer for the copy");
        }
        return bytes.toByteArray();
    }

    /** A lossy WebP copy; empty (and JPEG/PNG from then on) when the WebP writer cannot run here. */
    private Optional<byte[]> encodeWebp(BufferedImage image) throws IOException {
        var writers = ImageIO.getImageWritersByFormatName("webp");
        if (!writers.hasNext()) {
            webp = false;
            return Optional.empty();
        }
        var writer = writers.next();
        var bytes = new ByteArrayOutputStream();
        try (var out = ImageIO.createImageOutputStream(bytes)) {
            var param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionType(lossy(param.getCompressionTypes()));
            param.setCompressionQuality(WEBP_QUALITY);
            writer.setOutput(out);
            writer.write(null, new IIOImage(image, null, null), param);
        } catch (LinkageError e) {
            log.warn("The WebP writer cannot run on this server; copies are JPEG or PNG: {}", e.toString());
            webp = false;
            return Optional.empty();
        } finally {
            writer.dispose();
        }
        // After the stream is closed, which writes what it still held.
        return Optional.of(bytes.toByteArray());
    }

    private static String lossy(String[] types) {
        for (var type : types) {
            if (type.toLowerCase(java.util.Locale.ROOT).contains("lossy")) {
                return type;
            }
        }
        return types[0];
    }

    /** Halves the picture until close to the width, then draws it at the size, for a smooth result. */
    private static BufferedImage scale(BufferedImage image, int width, int height, boolean transparent) {
        var current = image;
        while (current.getWidth() / 2 >= width) {
            current = draw(current, current.getWidth() / 2, Math.max(1, current.getHeight() / 2), transparent);
        }
        return draw(current, width, height, transparent);
    }

    private static BufferedImage draw(BufferedImage image, int width, int height, boolean transparent) {
        var result = new BufferedImage(width, height, transparent ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = result.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            if (!transparent) {
                graphics.setColor(Color.WHITE);
                graphics.fillRect(0, 0, width, height);
            }
            graphics.drawImage(image, 0, 0, width, height, null);
        } finally {
            graphics.dispose();
        }
        return result;
    }
}
