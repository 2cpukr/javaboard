package com.javaboard.service.storage;

import com.javaboard.domain.common.ImageType;
import com.javaboard.domain.common.Sha256;
import com.javaboard.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Images anyone may see, kept in one folder on the server's disk (banners, member level icons, nickname icons). Only PNG, JPEG, GIF
 * and WebP are kept, recognized by their content (never by the uploaded name or type, so an HTML or SVG file cannot
 * pass as an image), up to a size. Each file gets a new random name with its type's extension, which is all the
 * database stores; the site serves it at {@code <urlPrefix><name>} ({@code PublicImageResponses}).
 */
public class PublicImageStore {

    /** The names this store gives: 32 hex characters and an image extension. */
    public static final String FILE_NAME = "^[0-9a-f]{32}\\.(png|jpg|gif|webp)$";

    /** A stored image as read back: where it is and its media type. */
    public record StoredImage(Path path, String mediaType) {
    }

    private final Path directory;
    private final long maxBytes;
    private final String urlPrefix;

    public PublicImageStore(Path directory, DataSize maxSize, String urlPrefix) {
        this.directory = directory.toAbsolutePath().normalize();
        this.maxBytes = maxSize.toBytes();
        this.urlPrefix = urlPrefix;
    }

    /** The largest image the store takes. */
    public long maxBytes() {
        return maxBytes;
    }

    /** Where the site serves a stored image ({@code null} for none). */
    public String urlOf(String imageFile) {
        return imageFile == null ? null : urlPrefix + imageFile;
    }

    /** Keeps an uploaded image under a new name and returns that name. */
    public String store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "file", "이미지 파일을 고르세요.");
        }
        if (file.getSize() > maxBytes) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "file",
                    "이미지는 " + DataSize.ofBytes(maxBytes).toKilobytes() + "KB 이하여야 합니다.");
        }
        try (InputStream in = file.getInputStream()) {
            byte[] head = in.readNBytes(ImageType.HEAD_LENGTH);
            var kind = ImageType.of(head).orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "file",
                    "PNG, JPEG, GIF, WebP 이미지만 올릴 수 있습니다."));
            String name = LocalFiles.randomName() + "." + kind.extension();
            LocalFiles.write(file, directory.resolve(name));
            return name;
        } catch (IOException exception) {
            throw new IllegalStateException("Could not store an image", exception);
        }
    }

    /** Keeps an image the site made (already checked) under a new name and returns that name. */
    public String store(byte[] content, ImageType kind) {
        try {
            String name = LocalFiles.randomName() + "." + kind.extension();
            LocalFiles.write(content, directory.resolve(name));
            return name;
        } catch (IOException exception) {
            throw new IllegalStateException("Could not store an image", exception);
        }
    }

    /** Keeps another copy of a stored image, for a second owner, and returns its name ({@code null} for none). */
    public String copy(String imageFile) {
        var image = find(imageFile).orElse(null);
        if (image == null) {
            return null;
        }
        try {
            String name = LocalFiles.randomName() + imageFile.substring(imageFile.lastIndexOf('.'));
            LocalFiles.write(Files.readAllBytes(image.path()), directory.resolve(name));
            return name;
        } catch (IOException exception) {
            throw new IllegalStateException("Could not copy an image", exception);
        }
    }

    /** Keeps an image the site made under a name of the store's kind that goes with another image's ({@link #nameBeside}). */
    public void storeBeside(String imageFile, byte[] content) {
        write(nameBeside(imageFile), content);
    }

    /** Keeps an image the site made under this name of the store's kind. */
    protected void write(String imageFile, byte[] content) {
        try {
            LocalFiles.write(content, directory.resolve(imageFile));
        } catch (IOException exception) {
            throw new IllegalStateException("Could not store an image", exception);
        }
    }

    /**
     * The name of the second file kept with a stored image (the same picture in another size), worked out from its name, so
     * the database stores only the one. Whether there is such a file: {@link #exists}.
     */
    public static String nameBeside(String imageFile) {
        return Sha256.hex(imageFile).substring(0, 32) + imageFile.substring(imageFile.lastIndexOf('.'));
    }

    public boolean exists(String imageFile) {
        return find(imageFile).isPresent();
    }

    /** The stored image with this name, if the name is one the store gives and the file is there. */
    public Optional<StoredImage> find(String imageFile) {
        if (imageFile == null || !imageFile.matches(FILE_NAME)) {
            return Optional.empty();
        }
        Path path = directory.resolve(imageFile);
        return Files.isRegularFile(path)
                ? ImageType.byExtension(imageFile).map(kind -> new StoredImage(path, kind.mediaType()))
                : Optional.empty();
    }

    /**
     * The names of the stored images last written before {@code before}, for clearing the ones nothing uses (an image
     * uploaded in a dialog that was then closed without saving). Empty when the folder is not there yet.
     */
    public List<String> namesWrittenBefore(Instant before) {
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        try (var files = Files.list(directory)) {
            return files.filter(path -> path.getFileName().toString().matches(FILE_NAME))
                    .filter(path -> writtenBefore(path, before))
                    .map(path -> path.getFileName().toString()).toList();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not list " + directory, exception);
        }
    }

    private static boolean writtenBefore(Path path, Instant before) {
        try {
            return Files.getLastModifiedTime(path).toInstant().isBefore(before);
        } catch (IOException gone) {
            return false;
        }
    }

    /** Removes a stored image now; a missing file or a name the store does not give is fine. */
    public void delete(String imageFile) {
        find(imageFile).ifPresent(image -> LocalFiles.delete(image.path()));
    }

    /** Removes the file once the current transaction commits (at once outside one); a missing file is fine. */
    public void deleteAfterCommit(String imageFile) {
        if (imageFile != null) {
            find(imageFile).ifPresent(image -> LocalFiles.deleteAfterCommit(image.path()));
        }
    }
}
