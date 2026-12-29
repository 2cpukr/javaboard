package com.javaboard.repository.link;

import com.javaboard.domain.link.LinkSummaryRemoval;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface LinkSummaryRemovalRepository extends JpaRepository<LinkSummaryRemoval, Long> {

    List<LinkSummaryRemoval> findByArticleId(Long articleId);

    @Modifying
    @Query("DELETE FROM LinkSummaryRemoval removal WHERE removal.articleId = :articleId")
    void deleteByArticle(Long articleId);
}
