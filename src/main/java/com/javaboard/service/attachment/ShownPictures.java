package com.javaboard.service.attachment;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.service.common.RecentCache;
import com.javaboard.service.storage.FileToSend;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.time.Duration;
import java.util.function.Supplier;

/**
 * The pictures shown in posts, without asking the database again for what was checked a moment ago
 * ({@code javaboard.attachment.picture-cache}, 60 s; 0: off). A page with pictures asks for each of them in a request
 * of its own, so two things are remembered on this server:
 * <ul>
 *   <li>which file a picture is (the same for every reader), and</li>
 *   <li>that a reader opened a post ({@link AttachmentFileService#image} passed: the board's READ, a secret post's
 *       readers, the points for reading), so the post's other pictures need no check again. Visitors (not signed in)
 *       share one entry per post; a member's and an administrator's are their own.</li>
 * </ul>
 * A change (a post made secret or deleted, a permission taken away) reaches the pictures within that time; a deleted
 * file is never sent. The file itself and the original image are always checked and recorded.
 */
@Component
public class ShownPictures {

    private static final int MAX_ENTRIES = 5_000;

    private record PictureKey(Long boardId, Long articleId, Long fileId, boolean small) {
    }

    private record OpenedKey(Long userId, boolean staff, Long boardId, Long articleId) {
    }

    private final AttachmentFileService files;
    private final ThumbnailQueue thumbnails;
    private final RecentCache<PictureKey, FileToSend> pictures;
    private final RecentCache<OpenedKey, Boolean> opened;
    private final boolean on;

    public ShownPictures(AttachmentFileService files, ThumbnailQueue thumbnails,
                         @Value("${javaboard.attachment.picture-cache:60s}") Duration timeToLive) {
        this.files = files;
        this.thumbnails = thumbnails;
        this.on = !timeToLive.isZero() && !timeToLive.isNegative();
        var kept = on ? timeToLive : Duration.ofNanos(1);
        this.pictures = new RecentCache<>(MAX_ENTRIES, kept);
        this.opened = new RecentCache<>(MAX_ENTRIES, kept);
    }

    /**
     * The picture to send, as {@link AttachmentFileService#image} decides it. The reader's permissions are only asked
     * for when the post was not opened by this reader a moment ago. A picture uploaded just now is sent once its smaller
     * copies are made ({@link ThumbnailQueue#await}).
     */
    public FileToSend image(Board board, Long articleId, Long fileId, boolean small, Supplier<BoardPermissions> permissions,
                            AttachmentFileService.Requester requester) {
        thumbnails.await(ThumbnailTarget.ATTACHMENT, fileId);
        if (!on) {
            return files.image(board, articleId, fileId, small, permissions.get(), requester);
        }
        var pictureKey = new PictureKey(board.getId(), articleId, fileId, small);
        var openedKey = new OpenedKey(requester.userId(), requester.staff(), board.getId(), articleId);
        // A kept picture whose file is gone (deleted, or its copy made anew) is looked up again.
        var kept = pictures.get(pictureKey).filter(file -> Files.isRegularFile(file.path()));
        boolean wasOpened = opened.get(openedKey).isPresent();
        FileToSend file;
        if (kept.isPresent() && wasOpened) {
            return kept.get();
        } else if (kept.isPresent()) {
            files.openForPicture(board, articleId, permissions.get(), requester);
            file = kept.get();
        } else if (wasOpened) {
            file = files.shownFile(board, articleId, fileId, small);
        } else {
            file = files.image(board, articleId, fileId, small, permissions.get(), requester);
        }
        pictures.put(pictureKey, file);
        opened.put(openedKey, Boolean.TRUE);
        return file;
    }
}
