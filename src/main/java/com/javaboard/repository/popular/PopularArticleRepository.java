package com.javaboard.repository.popular;

import com.javaboard.domain.popular.PopularArticle;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PopularArticleRepository extends JpaRepository<PopularArticle, Long> {

    /** What may make a post popular (posts never: notices, secret posts, posts of 1:1 문의 boards, boards not taking part). */
    String CANDIDATES = "select new com.javaboard.repository.popular.PopularCandidate(a.id, b.id, a.recommendCount, "
            + "a.viewCount, b.popularEnabled, b.popularMinRecommends, b.popularMinViews) from Article a join a.board b "
            + "where b.popularEnabled = true and a.notice = false and a.secret = false "
            + "and b.listScope <> com.javaboard.domain.board.ListScope.OWN "
            + "and not exists (select p.id from PopularArticle p where p.articleId = a.id) ";

    /** Those of these posts that may become popular (their views or votes changed), in one query. */
    @Query(CANDIDATES + "and a.id in :articleIds")
    List<PopularCandidate> candidatesAmong(@Param("articleIds") Collection<Long> articleIds);

    /** The board's posts that meet its criteria and are not registered yet. */
    @Query(CANDIDATES + "and b.id = :boardId and ((b.popularMinRecommends > 0 and a.recommendCount >= b.popularMinRecommends) "
            + "or (b.popularMinViews > 0 and a.viewCount >= b.popularMinViews))")
    List<PopularCandidate> candidates(Long boardId);

    Optional<PopularArticle> findByArticleId(Long articleId);

    /**
     * The home page's popular posts (인기글 widget): registered, not blocked, newest registration first, leaving out
     * posts made a notice or secret after they became popular. Only the list's columns (no body).
     */
    @Query("select a from PopularArticle p, com.javaboard.domain.board.ArticleSummary a join fetch a.board "
            + "where a.id = p.articleId and a.board.id = p.boardId and p.blockedAt is null "
            + "and a.notice = false and a.secret = false order by p.createdAt desc, p.id desc")
    List<com.javaboard.domain.board.ArticleSummary> shownOnHome(Pageable limit);

    /** Newest first, of one board or all ({@code boardId} null), registered or blocked ({@code blocked} null: both). */
    @Query(value = "select p from PopularArticle p where (:boardId is null or p.boardId = :boardId) "
            + "and (:blocked is null or (:blocked = true and p.blockedAt is not null) or (:blocked = false and p.blockedAt is null)) "
            + "order by p.createdAt desc, p.id desc",
            countQuery = "select count(p) from PopularArticle p where (:boardId is null or p.boardId = :boardId) "
                    + "and (:blocked is null or (:blocked = true and p.blockedAt is not null) or (:blocked = false and p.blockedAt is null))")
    Page<PopularArticle> page(Long boardId, Boolean blocked, Pageable pageable);

    @Modifying(flushAutomatically = true)
    @Query("delete from PopularArticle p where p.articleId = :articleId")
    void deleteByArticle(Long articleId);
}
