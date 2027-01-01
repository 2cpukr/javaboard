package com.javaboard.repository.link;

import com.javaboard.domain.link.PostLink;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;

/** Which links stand in which posts; what "오늘의 링크" lists of them is asked through {@link ListedLinks}. */
public interface PostLinkRepository extends JpaRepository<PostLink, Long> {

    List<PostLink> findByArticleId(Long articleId);

    /** The posts since then, after this id, whose text has an address and that have no link here; the lowest ids first. */
    @Query("""
            SELECT article.id FROM Article article
            WHERE article.createdAt >= :since AND article.id > :after AND article.secret = FALSE AND article.content LIKE '%http%'
              AND NOT EXISTS (SELECT 1 FROM PostLink link WHERE link.articleId = article.id)
            ORDER BY article.id""")
    List<Long> findPostsWithoutLinks(Instant since, long after, Limit limit);

    @Modifying
    @Query("DELETE FROM PostLink link WHERE link.articleId = :articleId")
    int deleteByArticle(Long articleId);

    @Modifying
    @Query("DELETE FROM PostLink link WHERE link.articleId = :articleId AND link.addressKey = :addressKey")
    int deleteFromArticle(Long articleId, String addressKey);
}
