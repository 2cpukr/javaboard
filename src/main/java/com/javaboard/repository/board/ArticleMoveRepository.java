package com.javaboard.repository.board;

import com.javaboard.domain.board.ArticleMove;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface ArticleMoveRepository extends JpaRepository<ArticleMove, Long> {

    Optional<ArticleMove> findByOldArticleId(Long oldArticleId);

    /** Earlier moves that led to a post moved again now lead to its new post. */
    @Modifying(flushAutomatically = true)
    @Query("update ArticleMove m set m.newArticleId = :toArticleId, m.newBoardId = :toBoardId where m.newArticleId = :fromArticleId")
    int repoint(Long fromArticleId, Long toArticleId, Long toBoardId);

    @Modifying(flushAutomatically = true)
    @Query("delete from ArticleMove m where m.newArticleId = :articleId")
    void deleteLeadingTo(Long articleId);
}
