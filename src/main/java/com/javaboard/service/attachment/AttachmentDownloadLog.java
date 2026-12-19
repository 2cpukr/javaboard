package com.javaboard.service.attachment;

import com.javaboard.domain.attachment.AccessType;
import com.javaboard.domain.attachment.ArticleAttachment;
import com.javaboard.domain.attachment.AttachmentDownload;
import com.javaboard.repository.attachment.AttachmentDownloadRepository;
import com.javaboard.service.visitor.VisitorAgent;
import org.springframework.stereotype.Component;

/**
 * The download history ({@code attachment_downloads}): every download and original-image opening with the member
 * (none for visitors), IP address, User-Agent and time, kept as long as the setting
 * {@code log.download_retention_months} ({@code LogRetention} drops past months).
 */
@Component
public class AttachmentDownloadLog {

    private final AttachmentDownloadRepository downloads;

    public AttachmentDownloadLog(AttachmentDownloadRepository downloads) {
        this.downloads = downloads;
    }

    /** Records one download in the caller's transaction. */
    void record(ArticleAttachment attachment, Long boardId, AccessType type, Long userId, String ipAddress,
                String userAgent) {
        downloads.save(new AttachmentDownload(attachment, boardId, type, userId, ipAddress,
                VisitorAgent.forStorage(userAgent, AttachmentDownload.MAX_USER_AGENT)));
    }
}
