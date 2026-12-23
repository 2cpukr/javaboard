package com.javaboard.repository.collection;

import com.javaboard.domain.collection.SiteCollection;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface SiteCollectionRepository extends JpaRepository<SiteCollection, Long> {

    /** Every site collection in its order, with how each looks. */
    @Query("select s from SiteCollection s join fetch s.collection order by s.sortOrder, s.id")
    List<SiteCollection> findInOrder();

    @Query("select s from SiteCollection s join fetch s.collection c where c.publicKey = :key")
    Optional<SiteCollection> findByKey(String key);

    @Query("select s from SiteCollection s join fetch s.collection where s.id = :id")
    Optional<SiteCollection> findWithLook(Long id);

    Optional<SiteCollection> findByManagerId(Long managerId);

    @Query("select count(s) > 0 from SiteCollection s where s.collection.id = :collectionId and s.managerId = :userId")
    boolean isManagedBy(Long collectionId, Long userId);

    /** Locked until the transaction ends: changes of one site collection are made one at a time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from SiteCollection s where s.id = :id")
    Optional<SiteCollection> lock(Long id);

    /** Locks them all, in one order: a post taken down meets no manager adding it at that moment. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from SiteCollection s order by s.id")
    List<SiteCollection> lockAll();

    /** The site collections the post is in, in their order. */
    @Query("select s from SiteCollection s join fetch s.collection c where c.id in "
            + "(select i.collectionId from PostCollectionItem i where i.articleId = :articleId) order by s.sortOrder, s.id")
    List<SiteCollection> findHolding(Long articleId);

    /** Whether the post, on this board, is in an open site collection. */
    @Query("select count(i) > 0 from PostCollectionItem i join PostCollection c on c.id = i.collectionId "
            + "where i.articleId = :articleId and i.boardId = :boardId and c.memberId is null and c.open = true")
    boolean isInOpen(Long boardId, Long articleId);

    @Modifying
    @Query("update SiteCollection s set s.managerId = null where s.managerId = :userId")
    int releaseManager(Long userId);
}
