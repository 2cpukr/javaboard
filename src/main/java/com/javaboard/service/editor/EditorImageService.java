package com.javaboard.service.editor;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.editor.EditorImage;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.editor.UploadedImage;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.editor.EditorImageRepository;
import com.javaboard.service.attachment.AttachmentLimits;
import com.javaboard.service.attachment.AttachmentStore;
import com.javaboard.service.attachment.StoredFiles;
import com.javaboard.service.attachment.ThumbnailTarget;
import com.javaboard.service.attachment.ImageUploads;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.ArticleReading;
import com.javaboard.service.storage.FileToSend;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Optional;
import java.util.function.LongFunction;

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

    private static final String IMAGE_FEATURE = "image";

    private final EditorImageRepository images;
    private final AttachmentStore store;
    private final AttachmentLimits limits;
    private final EditorFeatures features;
    private final ArticleReading reading;
    private final ImageUploads uploads;
    private final StoredFiles files;

    public EditorImageService(EditorImageRepository images, AttachmentStore store, AttachmentLimits limits,
                              EditorFeatures features, ArticleReading reading,
                              ImageUploads uploads, StoredFiles files) {
        this.uploads = uploads;
        this.files = files;
        this.reading = reading;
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
        var stored = uploads.store(file, memberId, maxBytes(board), "file");
        return view(board, keep(new EditorImage(board.getId(), memberId, stored), board));
    }

    /**
     * The image to show: an image in a post to those who may open the post ({@link ArticleReading#openFile}: readers
     * of its board, secret posts, reading points — like an attached picture), a loose one only to its uploader.
     * {@code permissions}: the viewer's on the image's post.
     */
    @Transactional
    public FileToSend send(Board board, Long imageId, boolean small, Long viewerId,
                           LongFunction<BoardPermissions> permissions) {
        var image = find(board, imageId);
        if (image.getArticleId() == null) {
            if (viewerId == null || !viewerId.equals(image.getUploaderId())) {
                throw missing();
            }
        } else {
            reading.openHead(board, image.getArticleId(), viewerId, permissions.apply(image.getArticleId()));
        }
        return store.picture(image.getStoredName(), image.getThumbnailName(), small, "image-" + image.getId())
                .orElseThrow(EditorImageService::missing);
    }

    /**
     * An image of a post as it was uploaded, where the board offers originals ("원본 보기 허용"), for those who may
     * download there, like an attached picture's. Neither recorded nor counted against a day's downloads.
     */
    @Transactional
    public FileToSend original(Board board, Long imageId, Long viewerId, LongFunction<BoardPermissions> permissions) {
        if (!board.getAttachments().originalView()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "이 게시판은 원본 보기를 제공하지 않습니다.");
        }
        var image = find(board, imageId);
        if (image.getArticleId() == null) {
            throw missing();
        }
        var allowed = permissions.apply(image.getArticleId());
        BoardAccess.require(allowed.download(), "이 게시판의 원본 사진을 볼 권한이 없습니다.");
        reading.openHead(board, image.getArticleId(), viewerId, allowed);
        return store.picture(image.getStoredName(), null, false, "image-" + image.getId())
                .orElseThrow(EditorImageService::missing);
    }

    /** The picture as this member uploaded it, in a post or not yet; empty for anyone else. */
    @Transactional(readOnly = true)
    public Optional<FileToSend> ownUpload(Board board, Long imageId, Long memberId) {
        return Optional.of(find(board, imageId)).filter(image -> memberId != null && memberId.equals(image.getUploaderId()))
                .flatMap(image -> store.picture(image.getStoredName(), null, false, "image-" + image.getId()));
    }

    private EditorImage find(Board board, Long imageId) {
        return images.findById(imageId).filter(found -> found.getBoardId().equals(board.getId()))
                .orElseThrow(EditorImageService::missing);
    }

    /** A copy of a post's image (and its files) tied to the copied post; empty when its file is missing. */
    Optional<EditorImage> duplicate(EditorImage image, Board board, Long articleId) {
        return files.copy(image).map(file -> keep(image.copyTo(board.getId(), articleId, file), board));
    }

    /** Saves an image's row; its smaller copies are made once it is saved. */
    private EditorImage keep(EditorImage image, Board board) {
        return files.keep(images, ThumbnailTarget.EDITOR, image, board.getAttachments().imageWidth());
    }

    /** Deletes images and, once the transaction commits, their files. */
    void delete(List<EditorImage> gone) {
        files.delete(images, gone);
    }

    /** An image's address and its size at most the board's width. */
    static UploadedImage view(Board board, EditorImage image) {
        int max = board.getAttachments().imageWidth();
        return new UploadedImage(image.getId(), url(board.getCode(), image.getId()), image.widthWithin(max),
                image.heightWithin(max));
    }

    static String url(String boardCode, Long imageId) {
        return "/boards/" + boardCode + "/images/" + imageId;
    }

    private static BusinessException missing() {
        return new BusinessException(HttpStatus.NOT_FOUND, "이미지를 찾을 수 없습니다.");
    }
}
