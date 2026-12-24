package com.javaboard.service.attachment;

import com.javaboard.domain.attachment.HasStoredFile;
import com.javaboard.domain.attachment.StoredFile;
import com.javaboard.repository.attachment.StoredFileRepository;

import java.util.Collection;
import java.util.Optional;
import java.util.Set;

/**
 * One table of files in the attachment folder: its pictures get their smaller copies later ({@link ThumbnailQueue}) and
 * the folder cleanup leaves its files ({@link AttachmentFolderCleanup}). A new table is a bean extending this with its
 * name and repository.
 */
public abstract class StoredFileKind<F extends HasStoredFile> implements ThumbnailTarget, AttachmentFolderUse {

    private final String kind;
    private final StoredFileRepository<F> files;

    protected StoredFileKind(String kind, StoredFileRepository<F> files) {
        this.kind = kind;
        this.files = files;
    }

    @Override
    public final String kind() {
        return kind;
    }

    @Override
    public Optional<StoredFile> file(Long id) {
        return files.findById(id).map(HasStoredFile::storedFile);
    }

    @Override
    public boolean attach(Long id, String thumbnailName) {
        return files.attachThumbnail(id, thumbnailName) > 0;
    }

    @Override
    public Set<String> inUse(Collection<String> storedNames) {
        return Set.copyOf(files.findStoredNames(storedNames));
    }
}
