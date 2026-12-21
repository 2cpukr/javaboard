package com.javaboard.service.attachment;

import com.javaboard.domain.attachment.StoredFile;
import com.javaboard.domain.board.CommentImage;
import com.javaboard.repository.board.CommentImageRepository;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** Comments' photos whose smaller copy is made later. */
@Component
class CommentThumbnailTarget implements ThumbnailTarget {

    static final String KIND = "COMMENT";

    private final CommentImageRepository images;

    CommentThumbnailTarget(CommentImageRepository images) {
        this.images = images;
    }

    @Override
    public String kind() {
        return KIND;
    }

    @Override
    public Optional<StoredFile> file(Long id) {
        return images.findById(id).map(CommentImage::storedFile);
    }

    @Override
    public boolean attach(Long id, String thumbnailName) {
        return images.attachThumbnail(id, thumbnailName) > 0;
    }
}
