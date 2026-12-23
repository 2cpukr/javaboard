package com.javaboard.repository.collection;

import com.javaboard.domain.collection.SiteCollectionTakedown;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Set;

public interface SiteCollectionTakedownRepository extends JpaRepository<SiteCollectionTakedown, Long> {

    @Query("select count(t) > 0 from SiteCollectionTakedown t where t.articleId = :articleId and t.allowedAt is null")
    boolean isDown(Long articleId);

    /** Of these posts, those their authors keep out of every site collection. */
    @Query("select t.articleId from SiteCollectionTakedown t where t.articleId in :articleIds and t.allowedAt is null")
    Set<Long> findDown(Collection<Long> articleIds);

    @Query("select t from SiteCollectionTakedown t where t.articleId = :articleId and t.allowedAt is null")
    List<SiteCollectionTakedown> findDownRows(Long articleId);

    /** One collection's requests, newest first. */
    @Query("select t from SiteCollectionTakedown t where t.siteCollectionId = :siteCollectionId order by t.id desc")
    List<SiteCollectionTakedown> findOf(Long siteCollectionId, Limit limit);

    long countBySiteCollectionId(Long siteCollectionId);

    long countBySiteCollectionIdAndSeenFalse(Long siteCollectionId);

    @Modifying
    @Query("update SiteCollectionTakedown t set t.seen = true where t.siteCollectionId = :siteCollectionId and t.seen = false")
    int see(Long siteCollectionId);

    /** The collection is going: what the authors asked for stays. */
    @Modifying
    @Query("update SiteCollectionTakedown t set t.siteCollectionId = null where t.siteCollectionId = :siteCollectionId")
    int leave(Long siteCollectionId);

    @Modifying
    @Query("delete from SiteCollectionTakedown t where t.articleId = :articleId")
    int removeArticle(Long articleId);

    /** A moved post's requests go with it. */
    @Modifying
    @Query("update SiteCollectionTakedown t set t.articleId = :movedId, t.boardId = :boardId where t.articleId = :articleId")
    int follow(Long articleId, Long movedId, Long boardId);
}
