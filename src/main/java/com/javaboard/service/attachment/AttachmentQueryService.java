package com.javaboard.service.attachment;

import com.javaboard.domain.attachment.ArticleAttachment;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.common.ImageType;
import com.javaboard.dto.attachment.AttachmentFormView;
import com.javaboard.dto.attachment.AttachmentView;
import com.javaboard.dto.attachment.PostAttachments;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.repository.attachment.ArticleAttachmentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/** Reads a post's attachments for its page and for the post form. */
@Service
public class AttachmentQueryService {

    private final ArticleAttachmentRepository attachments;
    private final AttachmentLimits limits;

    public AttachmentQueryService(ArticleAttachmentRepository attachments, AttachmentLimits limits) {
        this.attachments = attachments;
        this.limits = limits;
    }

    /** The post page's files and images; the caller has checked READ. */
    @Transactional(readOnly = true)
    public PostAttachments ofPost(Board board, Long articleId, String postUrl, BoardPermissions permissions) {
        var files = attachments.findByBoardIdAndArticleIdOrderByPositionAscIdAsc(board.getId(), articleId);
        if (files.isEmpty()) {
            return PostAttachments.NONE;
        }
        var rules = board.getAttachments();
        var views = files.stream().map(file -> view(file, postUrl, rules.imageWidth(),
                permissions.download(), rules.originalView())).toList();
        return new PostAttachments(views.stream().filter(file -> !file.image()).toList(),
                views.stream().filter(AttachmentView::image).toList(), rules.imagePosition(), permissions.download());
    }

    /**
     * The form's attachment part; {@code articleId} and {@code postUrl} null for a new post. Kept images carry their
     * picture address under {@code postUrl} (the form shows it small); nothing is offered for download.
     */
    @Transactional(readOnly = true)
    public AttachmentFormView form(Board board, Long articleId, String postUrl) {
        var rules = board.getAttachments();
        var existing = articleId == null ? List.<AttachmentView>of()
                : attachments.findByBoardIdAndArticleIdOrderByPositionAscIdAsc(board.getId(), articleId).stream()
                .map(file -> view(file, postUrl, rules.imageWidth(), false, false)).toList();
        long maxBytes = limits.maxBytes(rules);
        String accept = rules.imagesOnly()
                ? Arrays.stream(ImageType.values()).map(ImageType::mediaType).collect(Collectors.joining(","))
                : rules.extensionList().isEmpty() ? null
                : rules.extensionList().stream().map(extension -> "." + extension).collect(Collectors.joining(","));
        return new AttachmentFormView(rules.enabled(), rules.maxCount(), maxBytes, AttachmentNames.size(maxBytes),
                rules.extensionList(), rules.imagesOnly(), accept, existing);
    }

    private static AttachmentView view(ArticleAttachment file, String postUrl, int maxWidth, boolean download,
                                       boolean originalView) {
        var base = postUrl == null ? null : postUrl + "/files/" + file.getId();
        Integer width = file.getImageWidth();
        Integer height = file.getImageHeight();
        if (width != null && height != null && width > maxWidth) {
            height = Math.max(1, (int) Math.round((double) height * maxWidth / width));
            width = maxWidth;
        }
        return new AttachmentView(file.getId(), file.getOriginalName(), AttachmentNames.size(file.getFileSize()),
                file.getDownloadCount(), file.isImage(), file.isImage() && base != null ? base + "/image" : null,
                file.isImage() ? (width == null ? maxWidth : width) : null, file.isImage() ? height : null,
                download && !file.isImage() && base != null ? base : null,
                download && originalView && file.isImage() && base != null ? base + "/original" : null);
    }
}
