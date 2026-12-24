package com.javaboard.service.attachment;

import com.javaboard.domain.attachment.HasStoredFile;
import com.javaboard.domain.attachment.StoredFile;
import com.javaboard.repository.attachment.StoredFileRepository;
import com.javaboard.service.storage.LocalFiles;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Collection;
import java.util.Optional;

/** Saves, copies and deletes rows that keep a file in the attachment folder, together with their files. */
@Component
public class StoredFiles {

    private final AttachmentStore store;
    private final ThumbnailQueue thumbnails;

    StoredFiles(AttachmentStore store, ThumbnailQueue thumbnails) {
        this.store = store;
        this.thumbnails = thumbnails;
    }

    /**
     * Saves the row; its smaller copies, at most {@code maxWidth} wide, are made once the transaction commits.
     * {@code kind}: the {@link ThumbnailTarget#kind()} of its table.
     */
    public <F extends HasStoredFile> F keep(StoredFileRepository<F> files, String kind, F row, int maxWidth) {
        var saved = files.save(row);
        thumbnails.later(kind, saved.getId(), saved.storedFile(), maxWidth);
        return saved;
    }

    /** Copies of a row's files under new names, for a copied post; empty when the file is missing. */
    public Optional<StoredFile> copy(HasStoredFile row) {
        try {
            return store.duplicate(row.storedFile());
        } catch (IOException e) {
            throw new UncheckedIOException("Could not copy a stored file", e);
        }
    }

    /** Deletes the rows and, once the transaction commits, their files. */
    public <F extends HasStoredFile> void delete(StoredFileRepository<F> files, Collection<F> gone) {
        if (!gone.isEmpty()) {
            files.deleteAllInBatch(gone);
            deleteFiles(gone);
        }
    }

    /** Deletes only the files, once the transaction commits. */
    void deleteFiles(Collection<? extends HasStoredFile> gone) {
        gone.stream().map(HasStoredFile::storedFile)
                .forEach(file -> LocalFiles.deleteAfterCommit(store.paths(file.storedName(), file.thumbnailName())));
    }
}
