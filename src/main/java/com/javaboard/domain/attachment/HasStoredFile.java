package com.javaboard.domain.attachment;

/** A row that keeps a file in the attachment folder: a post's attachment, an editor image, a comment's photo. */
public interface HasStoredFile {

    Long getId();

    /** What is stored for it, to copy it, delete it or make its smaller copy. */
    StoredFile storedFile();
}
