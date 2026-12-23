package com.javaboard.service.collection;

import com.javaboard.repository.collection.PostCollectionImageRepository;
import com.javaboard.service.attachment.AttachmentFolderUse;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Set;

/** The pictures of members' collections (footer pictures not saved yet too: {@link CollectionImageCleaner}). */
@Component
class CollectionImagesInUse implements AttachmentFolderUse {

    private final PostCollectionImageRepository images;

    CollectionImagesInUse(PostCollectionImageRepository images) {
        this.images = images;
    }

    @Override
    public Set<String> inUse(Collection<String> storedNames) {
        return Set.copyOf(images.findStoredNames(storedNames));
    }
}
