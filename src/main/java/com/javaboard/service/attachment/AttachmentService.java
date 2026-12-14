package com.javaboard.service.attachment;

import com.javaboard.domain.attachment.ArticleAttachment;
import com.javaboard.domain.attachment.StoredFile;
import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.attachment.ArticleAttachmentRepository;
import com.javaboard.service.board.ArticleCopiedEvent;
import com.javaboard.service.board.ArticleDeletingEvent;
import com.javaboard.service.board.ArticleSavedEvent;
import com.javaboard.service.storage.LocalFiles;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashSet;
import java.util.List;

/**
 * Saves the files that come with a post form and removes those taken off, in the post's transaction
 * ({@link ArticleSavedEvent}): a refused file (count, size, extension, not an image on an images-only board) refuses
 * the whole save (409 on {@code files}, so the form shows why), and files written for a save that does not commit are
 * deleted again. Deleting a post deletes its attachments and, once committed, their files ({@link ArticleDeletingEvent}).
 */
@Service
public class AttachmentService {

    private final ArticleAttachmentRepository attachments;
    private final AttachmentStore store;
    private final AttachmentLimits limits;
    private final UploadQuota quota;
    private final ThumbnailQueue thumbnails;

    public AttachmentService(ArticleAttachmentRepository attachments, AttachmentStore store, AttachmentLimits limits,
                             UploadQuota quota, ThumbnailQueue thumbnails) {
        this.quota = quota;
        this.thumbnails = thumbnails;
        this.attachments = attachments;
        this.store = store;
        this.limits = limits;
    }

    @EventListener
    public void onArticleSaved(ArticleSavedEvent event) {
        var rules = event.board().getAttachments();
        var current = event.created() ? List.<ArticleAttachment>of()
                : attachments.findByBoardIdAndArticleIdOrderByPositionAscIdAsc(event.board().getId(), event.articleId());
        var removing = new HashSet<>(event.form().getRemoveFiles());
        var kept = current.stream().filter(file -> !removing.contains(file.getId())).toList();
        var added = event.form().getFiles();
        if (!added.isEmpty()) {
            check(rules, added, kept.size());
            quota.use(event.memberId(), added.size(), added.stream().mapToLong(MultipartFile::getSize).sum());
        }
        var removed = current.stream().filter(file -> removing.contains(file.getId())).toList();
        for (var file : removed) {
            LocalFiles.deleteAfterCommit(store.paths(file.getStoredName(), file.getThumbnailName()));
        }
        attachments.deleteAll(removed);
        int position = 0;
        for (var file : kept) {
            file.moveTo(position++);
        }
        for (var file : added) {
            keep(new ArticleAttachment(event.board().getId(), event.articleId(), position++, write(file, rules)),
                    rules.imageWidth());
        }
    }

    @EventListener
    public void onArticleDeleting(ArticleDeletingEvent event) {
        var files = attachments.findByBoardIdAndArticleIdOrderByPositionAscIdAsc(event.boardId(), event.articleId());
        for (var file : files) {
            LocalFiles.deleteAfterCommit(store.paths(file.getStoredName(), file.getThumbnailName()));
        }
        attachments.deleteAll(files);
        attachments.flush();
    }

    /** A copied post gets copies of the files, in their order. */
    @EventListener
    public void onArticleCopied(ArticleCopiedEvent event) {
        for (var file : attachments.findByBoardIdAndArticleIdOrderByPositionAscIdAsc(event.sourceBoardId(), event.sourceId())) {
            try {
                store.duplicate(file.storedFile()).ifPresent(copy -> keep(
                        new ArticleAttachment(event.target().getId(), event.copyId(), file.getPosition(), copy),
                        event.target().getAttachments().imageWidth()));
            } catch (IOException e) {
                throw new UncheckedIOException("Could not copy an attachment", e);
            }
        }
    }

    /** Saves a file's row; a picture saved without its smaller copy (the server was busy) gets it later. */
    private void keep(ArticleAttachment file, int imageWidth) {
        var saved = attachments.save(file);
        thumbnails.later(AttachmentThumbnailTarget.KIND, saved.getId(), saved.storedFile(), imageWidth);
    }

    /** Refuses the new files when the board takes none, too many, too big, of another extension or not images. */
    private void check(BoardAttachments rules, List<MultipartFile> added, int kept) {
        if (!rules.enabled()) {
            throw refusal("이 게시판에는 파일을 첨부할 수 없습니다.");
        }
        if (kept + added.size() > rules.maxCount()) {
            throw refusal("파일은 " + rules.maxCount() + "개까지 첨부할 수 있습니다.");
        }
        long maxBytes = limits.maxBytes(rules);
        for (var file : added) {
            var name = AttachmentNames.clean(file.getOriginalFilename());
            if (file.getSize() > maxBytes) {
                throw refusal(name + ": 파일은 " + AttachmentNames.size(maxBytes) + "까지 첨부할 수 있습니다.");
            }
            if (rules.imagesOnly()) {
                if (imageType(file)) {
                    continue;
                }
                throw refusal(name + ": 이미지 파일(PNG, JPEG, GIF, WebP)만 첨부할 수 있습니다.");
            }
            if (!rules.acceptsName(name)) {
                throw refusal(name + ": 첨부할 수 있는 파일 형식은 " + String.join(", ", rules.extensionList()) + "입니다.");
            }
        }
    }

    private static boolean imageType(MultipartFile file) {
        try {
            return AttachmentStore.imageType(file).isPresent();
        } catch (IOException e) {
            throw new IllegalStateException("Could not read an uploaded file", e);
        }
    }

    private StoredFile write(MultipartFile file, BoardAttachments rules) {
        try {
            var stored = store.store(file, AttachmentNames.clean(file.getOriginalFilename()), rules.imageWidth());
            LocalFiles.deleteOnRollback(store.paths(stored.storedName(), stored.thumbnailName()));
            return stored;
        } catch (IOException e) {
            throw new IllegalStateException("Could not store an attachment", e);
        }
    }

    private static BusinessException refusal(String message) {
        return new BusinessException(HttpStatus.CONFLICT, "files", message);
    }
}
