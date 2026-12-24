package com.javaboard.service.collection;

import com.javaboard.domain.collection.PostCollectionImage;
import com.javaboard.repository.collection.PostCollectionImageRepository;
import com.javaboard.service.attachment.StoredFileKind;
import org.springframework.stereotype.Component;

/** The pictures of members' collections (footer pictures not saved yet too: {@link CollectionImageCleaner}). */
@Component
class CollectionImageKind extends StoredFileKind<PostCollectionImage> {

    CollectionImageKind(PostCollectionImageRepository files) {
        super(CollectionImages.THUMBNAILS, files);
    }
}
