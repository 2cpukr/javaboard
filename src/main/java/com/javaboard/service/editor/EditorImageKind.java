package com.javaboard.service.editor;

import com.javaboard.domain.editor.EditorImage;
import com.javaboard.repository.editor.EditorImageRepository;
import com.javaboard.service.attachment.StoredFileKind;
import org.springframework.stereotype.Component;

/** The web editor's images (in a post or not yet: {@link EditorImageCleaner} removes those after a day). */
@Component
class EditorImageKind extends StoredFileKind<EditorImage> {

    EditorImageKind(EditorImageRepository files) {
        super(EDITOR, files);
    }
}
