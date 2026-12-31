package com.javaboard.service.member.icon;

import com.javaboard.domain.common.ImageType;
import com.javaboard.service.member.level.LevelIconStore;
import com.javaboard.service.storage.ImageDimensions;
import com.javaboard.service.storage.UploadedPicture;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;

/**
 * The two pictures kept for a nickname icon: the small one shown instead of the name, in the size of
 * {@link MemberIconSettings}, and the large one ({@link LevelIconStore#nameBeside}), from which the small one can be drawn
 * again when that size changes ({@link MemberIconResize}). The small one is drawn without the picture's blank margin
 * ({@link BlankMargin}), so the icon starts where the text above and below it does; the large one keeps the picture as it
 * was uploaded.
 */
@Component
class MemberIconPictures {

    private static final Set<ImageType> ACCEPTED = Set.of(ImageType.PNG, ImageType.JPEG, ImageType.GIF, ImageType.WEBP);

    /** The large picture: twice the largest it is shown at (내 정보, my-page.css {@code .my-face}). */
    private static final int LARGE_WIDTH = 240;
    private static final int LARGE_HEIGHT = 120;

    /** Both as PNGs. */
    record Pictures(byte[] small, byte[] large) {
    }

    private final MemberIconSettings settings;
    private final LevelIconStore store;

    MemberIconPictures(MemberIconSettings settings, LevelIconStore store) {
        this.settings = settings;
        this.store = store;
    }

    /** An uploaded picture's, or a 400 that says what is wrong with it. */
    Pictures of(MultipartFile file) {
        var picture = UploadedPicture.read(file, "아이콘", settings.maxBytes(), ACCEPTED,
                Math.max(settings.maxWidth() * 2, LARGE_WIDTH), Math.max(settings.height() * 2, LARGE_HEIGHT));
        return from(UploadedPicture.fit(picture, LARGE_WIDTH, LARGE_HEIGHT, 0, 0));
    }

    /** Stores both; the name the database keeps. */
    String store(Pictures pictures) {
        var name = store.store(pictures.small(), ImageType.PNG);
        store.storeBeside(name, pictures.large());
        return name;
    }

    /** Removes both now. */
    void delete(String iconFile) {
        store.delete(iconFile);
        store.delete(LevelIconStore.nameBeside(iconFile));
    }

    /** Removes both once the current transaction commits. */
    void deleteAfterCommit(String iconFile) {
        store.deleteAfterCommit(iconFile);
        store.deleteAfterCommit(LevelIconStore.nameBeside(iconFile));
    }

    /**
     * The pictures of a stored icon drawn again from its large one, in the size set now; empty when its small one is just
     * that already or its file is gone. An icon from before large pictures were kept is drawn from its small one, without the
     * transparent band around it, which then is its large one.
     */
    Optional<Pictures> redrawn(String iconFile) {
        var small = store.find(iconFile).orElse(null);
        if (small == null) {
            return Optional.empty();
        }
        var large = store.find(LevelIconStore.nameBeside(iconFile)).orElse(null);
        if (large == null) {
            return Optional.of(from(withoutBand(read(small.path()))));
        }
        var kept = read(large.path());
        var picture = BlankMargin.cut(kept);
        boolean sameSize = ImageDimensions.of(small.path())
                .filter(smallSize(new Dimension(picture.getWidth(), picture.getHeight()))::equals).isPresent();
        // One with a margin may have been drawn with it in the same size: only its pixels tell.
        if (sameSize && (picture == kept || Arrays.equals(small(picture), bytes(small.path())))) {
            return Optional.empty();
        }
        return Optional.of(from(kept));
    }

    private Pictures from(BufferedImage large) {
        return new Pictures(small(BlankMargin.cut(large)), UploadedPicture.png(large));
    }

    /** Fitted into twice the shown size, on a band exactly twice the shown height. */
    private byte[] small(BufferedImage picture) {
        return UploadedPicture.png(UploadedPicture.fit(picture, settings.maxWidth() * 2,
                settings.drawnHeight(picture.getWidth(), picture.getHeight()) * 2, 0, settings.height() * 2));
    }

    /** The size {@link #small} gives a picture of this size. */
    private Dimension smallSize(Dimension picture) {
        var drawn = UploadedPicture.fitted(picture.width, picture.height, settings.maxWidth() * 2,
                settings.drawnHeight(picture.width, picture.height) * 2);
        return new Dimension(drawn.width, settings.height() * 2);
    }

    private static BufferedImage read(Path file) {
        try {
            var picture = ImageIO.read(file.toFile());
            if (picture == null) {
                throw new IOException("Not a picture");
            }
            return picture;
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static byte[] bytes(Path file) {
        try {
            return Files.readAllBytes(file);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /** Without the rows above and below that show nothing; the picture itself when all of it shows nothing. */
    private static BufferedImage withoutBand(BufferedImage picture) {
        int top = 0;
        int bottom = picture.getHeight();
        while (top < bottom && clear(picture, top)) {
            top++;
        }
        while (bottom > top && clear(picture, bottom - 1)) {
            bottom--;
        }
        return top == bottom ? picture : picture.getSubimage(0, top, picture.getWidth(), bottom - top);
    }

    private static boolean clear(BufferedImage picture, int row) {
        for (int x = 0; x < picture.getWidth(); x++) {
            if (picture.getRGB(x, row) >>> 24 != 0) {
                return false;
            }
        }
        return true;
    }
}
