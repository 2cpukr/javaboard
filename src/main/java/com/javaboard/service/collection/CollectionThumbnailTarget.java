package com.javaboard.service.collection;

import com.javaboard.domain.attachment.StoredFile;
import com.javaboard.domain.collection.PostCollectionImage;
import com.javaboard.repository.collection.PostCollectionImageRepository;
import com.javaboard.service.attachment.ThumbnailTarget;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** Pictures of members' collections whose smaller copy is made later. */
@Component
class CollectionThumbnailTarget implements ThumbnailTarget {

    private final PostCollectionImageRepository images;

    CollectionThumbnailTarget(PostCollectionImageRepository images) {
        this.images = images;
    }

    @Override
    public String kind() {
        return CollectionImages.THUMBNAILS;
    }

    @Override
    public Optional<StoredFile> file(Long id) {
        return images.findById(id).map(PostCollectionImage::storedFile);
    }

    @Override
    public boolean attach(Long id, String thumbnailName) {
        return images.attachThumbnail(id, thumbnailName) > 0;
    }
}
