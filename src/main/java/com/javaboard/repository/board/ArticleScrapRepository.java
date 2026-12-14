package com.javaboard.repository.board;

import com.javaboard.domain.board.ArticleScrap;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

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
}
