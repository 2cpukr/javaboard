package com.javaboard.service.editor;

import com.javaboard.repository.editor.EditorImageRepository;
import com.javaboard.service.attachment.AttachmentFolderUse;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Set;

/** The editor images (in a post or not yet: {@link EditorImageCleaner} removes those after a day). */
@Component
class EditorImagesInUse implements AttachmentFolderUse {

    private final EditorImageRepository images;

    EditorImagesInUse(EditorImageRepository images) {
        this.images = images;
    }

    @Override
    public Set<String> inUse(Collection<String> storedNames) {
        return Set.copyOf(images.findStoredNames(storedNames));
    }
}
