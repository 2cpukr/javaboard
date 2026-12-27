package com.javaboard.service.attachment;

import com.javaboard.service.storage.FileToSend;
import com.javaboard.domain.attachment.AccessType;
import com.javaboard.domain.attachment.ArticleAttachment;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.attachment.ArticleAttachmentRepository;
import com.javaboard.repository.attachment.AttachmentDownloadRepository;
import com.javaboard.service.board.ArticleReading;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.visitor.VisitorAgent;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;

/**
 * Hands out an attachment's file after the board's checks: the picture shown in the post (its smaller copy when there
 * is one) to readers, a file that is not an image to those who may download (recorded, with the post's download count), and the
 * original image when the board offers it (recorded as well).
 */
@Service
public class AttachmentFileService {

    /** A file to send: where it is, the name to send it as and its media type ({@code null} for a download). */
    /** Who asks and for what, for the download history, its limits ({@code staff}: an administrator, not limited) and opening the post. */
    public record Requester(Long userId, String ipAddress, String userAgent, boolean staff, Asked asked) {
    }

    /**
     * What one request for a file asks for. A browser or download manager may take one file with several requests:
     * resuming a broken download, or taking it in parts at once ({@code Range}), and some ask for its size first
     * ({@code HEAD}). Only the request that starts the file is one download.
     */
    public enum Asked {
        /** The file from its first byte: one download. */
        WHOLE,
        /** The file from a later byte: the rest of a download already counted, when this requester has one. */
        REST,
        /** Only the headers ({@code HEAD}): nothing is sent, so nothing is counted. */
        HEADERS;

        /** From the request's method and {@code Range} header ({@code bytes=0-...} and several ranges start the file). */
        public static Asked of(String method, String range) {
            if ("HEAD".equalsIgnoreCase(method)) {
                return HEADERS;
            }
            if (range == null || !range.trim().startsWith("bytes=")) {
                return WHOLE;
            }
            var first = range.trim().substring("bytes=".length()).split(",")[0].trim();
            int dash = first.indexOf('-');
            if (dash <= 0) {
                // "-500" (the last bytes) or not a range at all.
                return dash == 0 ? REST : WHOLE;
            }
            var start = first.substring(0, dash).trim();
            return start.chars().allMatch(Character::isDigit) && !start.chars().allMatch(digit -> digit == '0') ? REST : WHOLE;
        }
    }

    /** How long after a counted download its later parts belong to it. */
    static final Duration SAME_DOWNLOAD = Duration.ofHours(24);

    private final ArticleAttachmentRepository attachments;
    private final DownloadQuota quota;
    private final AttachmentStore store;
    private final AttachmentDownloadLog downloadLog;
    private final ArticleReading reading;
    private final AttachmentDownloadRepository downloads;

    public AttachmentFileService(ArticleAttachmentRepository attachments, AttachmentDownloadRepository downloads,
                                 AttachmentStore store, AttachmentDownloadLog downloadLog, ArticleReading reading,
                                 DownloadQuota quota) {
        this.quota = quota;
        this.downloads = downloads;
        this.reading = reading;
        this.attachments = attachments;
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
        return shown(file, small);
    }

    /**
     * {@link #image} without opening the post, for a reader who opened it a moment ago ({@link ShownPictures}).
     */
    @Transactional(readOnly = true)
    public FileToSend shownFile(Board board, Long articleId, Long fileId, boolean small) {
        return shown(image(attachment(board, articleId, fileId)), small);
    }

    /** The checks of {@link #image} for a picture whose file is already known ({@link ShownPictures}). */
    @Transactional
    public void openForPicture(Board board, Long articleId, BoardPermissions permissions, Requester requester) {
        BoardAccess.require(permissions.read(), "이 게시판의 글을 볼 권한이 없습니다.");
        open(board, articleId, permissions, requester);
    }

    private FileToSend shown(ArticleAttachment file, boolean small) {
        var path = (small ? store.findSmall(file.getStoredName(), file.getThumbnailName())
                : store.findShown(file.getStoredName(), file.getThumbnailName())).orElseThrow(AttachmentFileService::missing);
        return new FileToSend(path, file.getOriginalName(), mediaType(path, file));
    }

    /** The file itself as a download: READ and DOWNLOAD, recorded. An image is only shown in the post, never sent this way. */
    @Transactional
    public FileToSend download(Board board, Long articleId, Long fileId, BoardPermissions permissions, Requester requester) {
        requireDownload(permissions);
        var file = attachment(board, articleId, fileId);
        if (file.isImage()) {
            throw missing();
        }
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
        reading.openHead(board, articleId, requester.userId(), permissions);
    }

    /**
     * Records a download or original, within the day's limits ({@link DownloadQuota}). A request for the headers
     * only, or for the rest of a file this member (this address for a visitor) took within {@link #SAME_DOWNLOAD}, is
     * that same download: not counted, recorded or limited again. The rest of a file never taken counts as a download,
     * so skipping the first byte does not get around the history and the limits. A search engine's download is
     * recorded and limited like any other (a User-Agent is easy to fake) but not added to the post's download count,
     * like its views (design review 21, R13).
     */
    private void record(Board board, ArticleAttachment file, AccessType type, Requester requester) {
        if (requester.asked() == Asked.HEADERS || requester.asked() == Asked.REST && tookRecently(file, requester)) {
            return;
        }
        quota.check(requester.userId(), requester.ipAddress(), requester.staff(), file.getFileSize());
        if (!VisitorAgent.isRobot(requester.userAgent())) {
            attachments.countDownload(board.getId(), file.getId());
        }
        downloadLog.record(file, board.getId(), type, requester.userId(), requester.ipAddress(), requester.userAgent());
    }

    private boolean tookRecently(ArticleAttachment file, Requester requester) {
        var since = Instant.now().minus(SAME_DOWNLOAD);
        return requester.userId() != null
                ? downloads.existsByAttachmentIdAndUserIdAndCreatedAtGreaterThanEqual(file.getId(), requester.userId(), since)
                : downloads.existsByAttachmentIdAndUserIdIsNullAndIpAddressAndCreatedAtGreaterThanEqual(file.getId(),
                        requester.ipAddress(), since);
    }

    private static void requireDownload(BoardPermissions permissions) {
        BoardAccess.require(permissions.read(), "이 게시판의 글을 볼 권한이 없습니다.");
        BoardAccess.require(permissions.download(), "이 게시판의 첨부 파일을 받을 권한이 없습니다.");
    }

    private ArticleAttachment attachment(Board board, Long articleId, Long fileId) {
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
