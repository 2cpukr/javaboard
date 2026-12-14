package com.javaboard.service.editor;

import com.javaboard.domain.attachment.StoredFile;
import com.javaboard.domain.editor.EditorImage;
import com.javaboard.repository.editor.EditorImageRepository;
import com.javaboard.service.attachment.ThumbnailTarget;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** Web editor images whose smaller copy is made later. */
@Component
class EditorThumbnailTarget implements ThumbnailTarget {

    static final String KIND = "EDITOR";

    private final EditorImageRepository images;

    EditorThumbnailTarget(EditorImageRepository images) {
        this.images = images;
    }

    @Override
    public String kind() {
        return KIND;
    }

    @Override
    public Optional<StoredFile> file(Long id) {
        return images.findById(id).map(EditorImage::storedFile);
    }

    @Override
    public boolean attach(Long id, String thumbnailName) {
        return images.attachThumbnail(id, thumbnailName) > 0;
    }
}
