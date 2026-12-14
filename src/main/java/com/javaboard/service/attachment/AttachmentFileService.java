package com.javaboard.service.attachment;

import com.javaboard.service.storage.FileToSend;
import com.javaboard.domain.attachment.AccessType;
import com.javaboard.domain.attachment.ArticleAttachment;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.attachment.ArticleAttachmentRepository;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.ArticleReading;
import com.javaboard.service.board.BoardAccess;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Hands out an attachment's file after the board's checks: the picture shown in the post (its smaller copy when there
 * is one) to readers, the file itself to those who may download (recorded, with the post's download count), and the
 * original image when the board offers it (recorded as well).
 */
@Service
public class AttachmentFileService {

    /** A file to send: where it is, the name to send it as and its media type ({@code null} for a download). */
    /** Who asks, for the download history and for opening the post ({@code staff}: an administrator). */
    public record Requester(Long userId, String ipAddress, String userAgent, boolean staff) {
    }

    private final ArticleAttachmentRepository attachments;
    private final DownloadQuota quota;
    private final ArticleQueryService articles;
    private final AttachmentStore store;
    private final AttachmentDownloadLog downloadLog;
    private final ArticleReading reading;

    public AttachmentFileService(ArticleAttachmentRepository attachments, ArticleQueryService articles,
                                 AttachmentStore store, AttachmentDownloadLog downloadLog, ArticleReading reading,
                                 DownloadQuota quota) {
        this.quota = quota;
        this.reading = reading;
        this.attachments = attachments;
        this.articles = articles;
        this.store = store;
        this.downloadLog = downloadLog;
    }

    /**
     * The picture shown in the post ({@code small}: the {@value AttachmentStore#SMALL_WIDTH}-pixel copy for picture lists
     * and small screens): READ only, not recorded. Opening it opens the post ({@link ArticleReading}).
     */
    @Transactional
    public FileToSend image(Board board, Long articleId, Long fileId, boolean small, BoardPermissions permissions,
                            Requester requester) {
        BoardAccess.require(permissions.read(), "이 게시판의 글을 볼 권한이 없습니다.");
        var file = image(attachment(board, articleId, fileId));
        open(board, articleId, permissions, requester);
        var path = (small ? store.findSmall(file.getStoredName(), file.getThumbnailName())
                : store.findShown(file.getStoredName(), file.getThumbnailName())).orElseThrow(AttachmentFileService::missing);
        return new FileToSend(path, file.getOriginalName(), mediaType(path, file));
    }

    /** The file itself as a download: READ and DOWNLOAD, recorded. */
    @Transactional
    public FileToSend download(Board board, Long articleId, Long fileId, BoardPermissions permissions, Requester requester) {
        requireDownload(permissions);
        var file = attachment(board, articleId, fileId);
        var path = store.find(file.getStoredName()).orElseThrow(AttachmentFileService::missing);
        open(board, articleId, permissions, requester);
        record(board, file, AccessType.DOWNLOAD, requester);
        return new FileToSend(path, file.getOriginalName(), null);
    }

    /** The original image opened in the browser, where the board offers it: READ and DOWNLOAD, recorded. */
    @Transactional
    public FileToSend original(Board board, Long articleId, Long fileId, BoardPermissions permissions, Requester requester) {
        requireDownload(permissions);
        if (!board.getAttachments().originalView()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "이 게시판은 원본 보기를 제공하지 않습니다.");
        }
        var file = image(attachment(board, articleId, fileId));
        var path = store.find(file.getStoredName()).orElseThrow(AttachmentFileService::missing);
        open(board, articleId, permissions, requester);
        record(board, file, AccessType.ORIGINAL, requester);
        return new FileToSend(path, file.getOriginalName(), file.getImageType().mediaType());
    }

    private void open(Board board, Long articleId, BoardPermissions permissions, Requester requester) {
        reading.open(board, articleId, requester.userId(), requester.staff(), permissions);
    }

    /** Records a download or original, within the day's limits ({@link DownloadQuota}). */
    private void record(Board board, ArticleAttachment file, AccessType type, Requester requester) {
        quota.check(requester.userId(), requester.ipAddress(), requester.staff(), file.getFileSize());
        attachments.countDownload(board.getId(), file.getId());
        downloadLog.record(file, board.getId(), type, requester.userId(), requester.ipAddress(), requester.userAgent());
    }

    private static void requireDownload(BoardPermissions permissions) {
        BoardAccess.require(permissions.read(), "이 게시판의 글을 볼 권한이 없습니다.");
        BoardAccess.require(permissions.download(), "이 게시판의 첨부 파일을 받을 권한이 없습니다.");
    }

    private ArticleAttachment attachment(Board board, Long articleId, Long fileId) {
        articles.find(board, articleId);
        return attachments.findByBoardIdAndArticleIdAndId(board.getId(), articleId, fileId).orElseThrow(AttachmentFileService::missing);
    }

    private static ArticleAttachment image(ArticleAttachment file) {
        if (!file.isImage()) {
            throw missing();
        }
        return file;
    }

    private static String mediaType(Path path, ArticleAttachment file) {
        try {
            return AttachmentStore.imageType(path).orElse(file.getImageType()).mediaType();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static BusinessException missing() {
        return new BusinessException(HttpStatus.NOT_FOUND, "첨부 파일을 찾을 수 없습니다.");
    }
}
