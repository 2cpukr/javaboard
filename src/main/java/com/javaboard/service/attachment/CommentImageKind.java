package com.javaboard.service.attachment;

import com.javaboard.domain.board.CommentImage;
import com.javaboard.repository.board.CommentImageRepository;
import org.springframework.stereotype.Component;

/** Comments' photos. */
@Component
class CommentImageKind extends StoredFileKind<CommentImage> {

    CommentImageKind(CommentImageRepository files) {
        super(COMMENT, files);
    }
}
