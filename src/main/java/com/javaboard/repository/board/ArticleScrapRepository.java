package com.javaboard.repository.board;

import com.javaboard.domain.board.ArticleScrap;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;


public interface ArticleScrapRepository extends JpaRepository<ArticleScrap, Long> {

    boolean existsByUserIdAndArticleId(Long userId, Long articleId);

    @Modifying
    @Query("delete from ArticleScrap s where s.userId = :userId and s.articleId = :articleId")
    int deleteMine(Long userId, Long articleId);

    @Modifying
    @Query("delete from ArticleScrap s where s.userId = :userId and s.id = :id")
    int deleteMineById(Long userId, Long id);

    @Modifying
    @Query("delete from ArticleScrap s where s.articleId = :articleId")
    void deleteByArticle(Long articleId);

    /** A moved post's scraps follow it to its new post (the post id and board change together, for the reference). */
    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE article_scraps SET article_id = :toArticleId, board_id = :toBoardId WHERE article_id = :fromArticleId",
            nativeQuery = true)
    int moveToPost(Long fromArticleId, Long toArticleId, Long toBoardId);
}
