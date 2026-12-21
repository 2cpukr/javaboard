package com.javaboard.service.attachment;

import com.javaboard.repository.attachment.ArticleAttachmentRepository;
import com.javaboard.service.board.PostWordScans;
import com.javaboard.service.wordfilter.WordScanSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.Limit;

/** Attachment file names, for the administrator's word search; a hit opens the post. */
@Configuration(proxyBeanMethods = false)
public class AttachmentWordScan {

    @Bean
    WordScanSource attachmentNameWordScan(ArticleAttachmentRepository attachments) {
        return PostWordScans.source("attachment", "첨부 파일 이름", 17, "",
                (before, size) -> attachments.findNamesBefore(before, Limit.of(size)));
    }
}
