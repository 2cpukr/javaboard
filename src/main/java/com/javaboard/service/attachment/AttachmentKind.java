package com.javaboard.service.attachment;

import com.javaboard.domain.attachment.ArticleAttachment;
import com.javaboard.repository.attachment.ArticleAttachmentRepository;
import org.springframework.stereotype.Component;

/** The files posts have as attachments. */
@Component
class AttachmentKind extends StoredFileKind<ArticleAttachment> {

    AttachmentKind(ArticleAttachmentRepository files) {
        super(ATTACHMENT, files);
    }
}
