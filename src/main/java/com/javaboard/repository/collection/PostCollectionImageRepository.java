package com.javaboard.repository.collection;

import com.javaboard.domain.collection.PostCollectionImage;
import com.javaboard.repository.attachment.StoredFileRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;

public interface PostCollectionImageRepository extends StoredFileRepository<PostCollectionImage> {

    List<PostCollectionImage> findByCollectionId(Long collectionId);

    List<PostCollectionImage> findByCollectionIdAndKind(Long collectionId, PostCollectionImage.Kind kind);

    long countByCollectionIdAndInUseFalse(Long collectionId);

    @Query("select i from PostCollectionImage i where i.collectionId in "
            + "(select c.id from PostCollection c where c.memberId = :memberId)")
    List<PostCollectionImage> findByMember(Long memberId);

    /** Footer pictures no saved footer has shown, uploaded before {@code before}. */
    @Query("select i from PostCollectionImage i where i.inUse = false and i.createdAt < :before")
    List<PostCollectionImage> findUnusedBefore(Instant before);
}
