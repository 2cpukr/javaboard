package com.javaboard.repository.board;

import com.javaboard.domain.board.ArticleVote;
import com.javaboard.domain.board.ArticleVoteId;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ArticleVoteRepository extends JpaRepository<ArticleVote, ArticleVoteId> {

    @Query("select v from ArticleVote v where v.boardId = :boardId and v.id.articleId = :articleId")
    List<ArticleVote> findAllOf(Long boardId, Long articleId);

    /** The member's vote on the post of the board (the board lets PostgreSQL read one partition). */
    @Query("select v from ArticleVote v where v.boardId = :boardId and v.id = :id")
    Optional<ArticleVote> findOne(Long boardId, ArticleVoteId id);

    /**
     * {@link #findOne} locked until the transaction ends ({@code FOR UPDATE}): the same member's other request (a
     * double click, a second tab) waits and then reads the vote as this one left it, so the post's counts change once.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from ArticleVote v where v.boardId = :boardId and v.id = :id")
    Optional<ArticleVote> findOneForUpdate(Long boardId, ArticleVoteId id);

    @Modifying
    @Query("delete from ArticleVote v where v.boardId = :boardId and v.id.articleId = :articleId")
    void deleteAllOf(Long boardId, Long articleId);
}
