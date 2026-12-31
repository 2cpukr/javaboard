package com.javaboard.repository.link;

import com.javaboard.domain.link.PostLink;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

/** Which links stand in which posts; what "오늘의 링크" lists of them is asked through {@link ListedLinks}. */
public interface PostLinkRepository extends JpaRepository<PostLink, Long> {

    List<PostLink> findByArticleId(Long articleId);

    @Modifying
    @Query("DELETE FROM PostLink link WHERE link.articleId = :articleId")
    int deleteByArticle(Long articleId);

    @Modifying
    @Query("DELETE FROM PostLink link WHERE link.articleId = :articleId AND link.addressKey = :addressKey")
    int deleteFromArticle(Long articleId, String addressKey);
}
