package com.javaboard.service.attachment;

import java.util.Collection;
import java.util.Set;

/**
 * A module that keeps files in the attachment folder ({@link AttachmentStore}): which stored names are its, so
 * {@link AttachmentFolderCleanup} leaves them and their copies. Post attachments and editor images each provide one; a
 * new kind of file in that folder adds a bean.
 */
public interface AttachmentFolderUse {

    /** Of {@code storedNames} (at most a few hundred), the ones this module has a row for. */
    Set<String> inUse(Collection<String> storedNames);
}
