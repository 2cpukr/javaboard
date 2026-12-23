package com.javaboard.repository.collection;

import com.javaboard.domain.collection.PostCollectionImage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface PostCollectionImageRepository extends JpaRepository<PostCollectionImage, Long> {

    List<PostCollectionImage> findByCollectionId(Long collectionId);

    List<PostCollectionImage> findByCollectionIdAndKind(Long collectionId, PostCollectionImage.Kind kind);

    long countByCollectionIdAndInUseFalse(Long collectionId);

    @Query("select i from PostCollectionImage i where i.collectionId in "
            + "(select c.id from PostCollection c where c.memberId = :memberId)")
    List<PostCollectionImage> findByMember(Long memberId);

    /** Of these stored names, those a collection's picture has (the folder cleanup's check). */
    @Query("select i.storedName from PostCollectionImage i where i.storedName in :names")
    List<String> findStoredNames(Collection<String> names);

    /** Footer pictures no saved footer has shown, uploaded before {@code before}. */
    @Query("select i from PostCollectionImage i where i.inUse = false and i.createdAt < :before")
    List<PostCollectionImage> findUnusedBefore(Instant before);

    /** Puts a smaller copy made later on a picture that has none. */
    @Modifying
    @Query("update PostCollectionImage i set i.thumbnailName = :name where i.id = :id and i.thumbnailName is null")
    int attachThumbnail(Long id, String name);
}
