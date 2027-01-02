package com.javaboard.repository.collection;

import com.javaboard.domain.collection.SiteCollection;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface SiteCollectionRepository extends JpaRepository<SiteCollection, Long> {

    /** The site's one, with how it looks (V225 made it). */
    @Query("select s from SiteCollection s join fetch s.collection")
    Optional<SiteCollection> find();

    /** Locked until the transaction ends: changes are made one at a time, and a post taken down meets no manager adding it. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from SiteCollection s")
    Optional<SiteCollection> lock();

    /** Whether the post is in it, open or not. */
    @Query("select count(i) > 0 from PostCollectionItem i join PostCollection c on c.id = i.collectionId "
            + "where i.articleId = :articleId and c.memberId is null")
    boolean holds(Long articleId);

    /** Whether the post, on this board, is in it while it is open. */
    @Query("select count(i) > 0 from PostCollectionItem i join PostCollection c on c.id = i.collectionId "
            + "where i.articleId = :articleId and i.boardId = :boardId and c.memberId is null and c.open = true")
    boolean isInOpen(Long boardId, Long articleId);
}
