package com.javaboard.service.attachment;

import com.javaboard.repository.board.CommentImageRepository;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Set;

/** Comments' photos, kept by the attachment folder cleanup. */
@Component
class CommentImagesInUse implements AttachmentFolderUse {

    private final CommentImageRepository images;

    CommentImagesInUse(CommentImageRepository images) {
        this.images = images;
    }

    @Override
    public Set<String> inUse(Collection<String> storedNames) {
        return Set.copyOf(images.findStoredNames(storedNames));
    }
}
