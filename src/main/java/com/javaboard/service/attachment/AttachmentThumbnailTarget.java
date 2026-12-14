package com.javaboard.service.attachment;

import com.javaboard.domain.attachment.ArticleAttachment;
import com.javaboard.domain.attachment.StoredFile;
import com.javaboard.repository.attachment.ArticleAttachmentRepository;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** Post attachments whose smaller copy is made later. */
@Component
class AttachmentThumbnailTarget implements ThumbnailTarget {

    static final String KIND = "ATTACHMENT";

    private final ArticleAttachmentRepository attachments;

    AttachmentThumbnailTarget(ArticleAttachmentRepository attachments) {
        this.attachments = attachments;
    }

    @Override
    public String kind() {
        return KIND;
    }

    @Override
    public Optional<StoredFile> file(Long id) {
        return attachments.findById(id).map(ArticleAttachment::storedFile);
    }

    @Override
    public boolean attach(Long id, String thumbnailName) {
        return attachments.attachThumbnail(id, thumbnailName) > 0;
    }
}
