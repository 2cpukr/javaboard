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

    /** Of these posts, those their authors keep out of the site's 모음. */
    @Query("select t.articleId from SiteCollectionTakedown t where t.articleId in :articleIds and t.allowedAt is null")
    Set<Long> findDown(Collection<Long> articleIds);

    @Query("select t from SiteCollectionTakedown t where t.articleId = :articleId and t.allowedAt is null")
    List<SiteCollectionTakedown> findDownRows(Long articleId);

    /** The requests, newest first. */
    @Query("select t from SiteCollectionTakedown t order by t.id desc")
    List<SiteCollectionTakedown> findNewest(Limit limit);

    long countBySeenFalse();

    @Modifying
    @Query("update SiteCollectionTakedown t set t.seen = true where t.seen = false")
    int seeAll();

    @Modifying
    @Query("delete from SiteCollectionTakedown t where t.articleId = :articleId")
    int removeArticle(Long articleId);

    /** A moved post's requests go with it. */
    @Modifying
    @Query("update SiteCollectionTakedown t set t.articleId = :movedId, t.boardId = :boardId where t.articleId = :articleId")
    int follow(Long articleId, Long movedId, Long boardId);
}
