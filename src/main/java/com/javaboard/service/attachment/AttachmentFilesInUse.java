package com.javaboard.service.attachment;

import com.javaboard.repository.attachment.ArticleAttachmentRepository;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Set;

/** The files posts have as attachments. */
@Component
class AttachmentFilesInUse implements AttachmentFolderUse {

    private final ArticleAttachmentRepository attachments;

    AttachmentFilesInUse(ArticleAttachmentRepository attachments) {
        this.attachments = attachments;
    }

    @Override
    public Set<String> inUse(Collection<String> storedNames) {
        return Set.copyOf(attachments.findStoredNames(storedNames));
    }
}
