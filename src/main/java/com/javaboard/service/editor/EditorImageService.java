package com.javaboard.service.editor;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.editor.EditorImage;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.editor.UploadedImage;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.repository.editor.EditorImageRepository;
import com.javaboard.service.attachment.AttachmentLimits;
import com.javaboard.service.attachment.AttachmentNames;
import com.javaboard.service.attachment.AttachmentStore;
import com.javaboard.service.attachment.ThumbnailQueue;
import com.javaboard.service.attachment.UploadQuota;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.SecretReaders;
import com.javaboard.service.storage.FileToSend;
import com.javaboard.service.storage.LocalFiles;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Images put into posts through the web editor. Uploading needs a signed-in member who may write or reply on a board
 * that uses the editor while images are allowed; only PNG, JPEG, GIF and WebP recognized by their content are taken
 * (any other file, a .doc for instance, is refused), at most the board's size. Files are kept like attachments (outside
 * the web folders, random names, a smaller copy of wide images) and sent only here: an image of a post to those who
 * may read the board (a secret post's only to those who see the post), an image not yet in a post only to its uploader.
 * Reads posts through the repository, since the post page's body renderer depends on this service.
 */
@Service
public class EditorImageService {

    /** Images a member may have uploaded within a day without putting them into a post. */
    static final int MAX_LOOSE_PER_DAY = 100;
    private static final String IMAGE_FEATURE = "image";

    private final EditorImageRepository images;
    private final AttachmentStore store;
    private final AttachmentLimits limits;
    private final EditorFeatures features;
    private final ArticleSummaryRepository articles;
    private final SecretReaders secretReaders;
    private final UploadQuota quota;
    private final ThumbnailQueue thumbnails;

    public EditorImageService(EditorImageRepository images, AttachmentStore store, AttachmentLimits limits,
                              EditorFeatures features, ArticleSummaryRepository articles, SecretReaders secretReaders,
                              UploadQuota quota, ThumbnailQueue thumbnails) {
        this.quota = quota;
        this.thumbnails = thumbnails;
        this.articles = articles;
        this.secretReaders = secretReaders;
        this.images = images;
        this.store = store;
        this.limits = limits;
        this.features = features;
    }

    /** The largest image the board takes: its own limit, at most the server's. */
    public long maxBytes(Board board) {
        return Math.min(board.getEditor().imageMaxBytes(), limits.serverMaxBytes());
    }

    @Transactional
    public UploadedImage upload(Board board, Long memberId, BoardPermissions permissions, MultipartFile file) {
        if (!board.getEditor().isRich()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "이 게시판은 웹편집기를 쓰지 않습니다.");
        }
        BoardAccess.require(permissions.write() || permissions.reply(), "이 게시판에 글을 쓸 권한이 없습니다.");
        BoardAccess.require(features.allowed().contains(IMAGE_FEATURE), "웹편집기에 이미지를 넣을 수 없습니다.");
        if (file == null || file.isEmpty()) {
            throw refused("이미지 파일을 고르세요.");
        }
        if (file.getSize() > maxBytes(board)) {
            throw refused("이미지는 " + AttachmentNames.size(maxBytes(board)) + "까지 올릴 수 있습니다.");
        }
        try {
            if (AttachmentStore.imageType(file).isEmpty()) {
                throw refused("이미지 파일(PNG, JPEG, GIF, WebP)만 올릴 수 있습니다.");
            }
            if (images.countByUploaderIdAndArticleIdIsNullAndCreatedAtAfter(memberId,
                    Instant.now().minus(Duration.ofDays(1))) >= MAX_LOOSE_PER_DAY) {
                throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS,
                        "글에 넣지 않은 이미지가 너무 많습니다. 글을 저장한 뒤 다시 올려 주세요.");
            }
            quota.use(memberId, 1, file.getSize());
            var stored = store.store(file, "image", board.getAttachments().imageWidth());
            var paths = store.paths(stored.storedName(), stored.thumbnailName());
            if (stored.width() == null || stored.height() == null) {
                LocalFiles.delete(paths);
                throw refused("이미지 크기를 읽을 수 없습니다. 다른 이미지를 올려 주세요.");
            }
            LocalFiles.deleteOnRollback(paths);
            var image = keep(new EditorImage(board.getId(), memberId, stored), board);
            return view(board, image);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not store an editor image", e);
        }
    }

    /**
     * The image to show: an image in a post to readers of its board who may see the post ({@code moderator}: an
     * administrator or a board manager), a loose one only to its uploader.
     */
    @Transactional(readOnly = true)
    public FileToSend send(Board board, Long imageId, boolean small, Long viewerId, boolean moderator,
                           BoardPermissions permissions) {
        var image = images.findById(imageId).filter(found -> found.getBoardId().equals(board.getId()))
                .orElseThrow(EditorImageService::missing);
        if (image.getArticleId() == null) {
            if (viewerId == null || !viewerId.equals(image.getUploaderId())) {
                throw missing();
            }
        } else {
            BoardAccess.require(permissions.read(), "이 게시판의 글을 볼 권한이 없습니다.");
            // Who may see the post, from its summary: an image request never reads the post's text.
            var article = articles.findOnBoard(board.getId(), image.getArticleId()).orElseThrow(EditorImageService::missing);
            secretReaders.require(board, article, viewerId, moderator);
        }
        var path = (small ? store.findSmall(image.getStoredName(), image.getThumbnailName())
                : store.findShown(image.getStoredName(), image.getThumbnailName())).orElseThrow(EditorImageService::missing);
        try {
            var type = AttachmentStore.imageType(path).orElseThrow(EditorImageService::missing);
            return new FileToSend(path, "image-" + image.getId() + "." + type.extension(), type.mediaType());
        } catch (IOException e) {
            throw missing();
        }
    }

    /** A copy of a post's image (and its files) tied to the copied post; empty when its file is missing. */
    Optional<EditorImage> duplicate(EditorImage image, Board board, Long articleId) {
        try {
            return store.duplicate(image.storedFile()).map(file -> keep(image.copyTo(board.getId(), articleId, file), board));
        } catch (IOException e) {
            throw new UncheckedIOException("Could not copy an editor image", e);
        }
    }

    /** Saves an image's row; a picture saved without its smaller copy (the server was busy) gets it later. */
    private EditorImage keep(EditorImage image, Board board) {
        var saved = images.save(image);
        thumbnails.later(EditorThumbnailTarget.KIND, saved.getId(), saved.storedFile(), board.getAttachments().imageWidth());
        return saved;
    }

    /** Deletes images and, once the transaction commits, their files. */
    void delete(java.util.List<EditorImage> gone) {
        if (!gone.isEmpty()) {
            images.deleteAllInBatch(gone);
            gone.forEach(image -> LocalFiles.deleteAfterCommit(store.paths(image.getStoredName(), image.getThumbnailName())));
        }
    }

    /** An image's address and its size at most the board's width. */
    static UploadedImage view(Board board, EditorImage image) {
        int max = board.getAttachments().imageWidth();
        int width = Math.min(image.getImageWidth(), max);
        int height = Math.max(1, (int) Math.round((double) image.getImageHeight() * width / image.getImageWidth()));
        return new UploadedImage(image.getId(), url(board.getCode(), image.getId()), width, height);
    }

    static String url(String boardCode, Long imageId) {
        return "/boards/" + boardCode + "/images/" + imageId;
    }

    private static BusinessException refused(String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, "file", message);
    }

    private static BusinessException missing() {
        return new BusinessException(HttpStatus.NOT_FOUND, "이미지를 찾을 수 없습니다.");
    }
}
