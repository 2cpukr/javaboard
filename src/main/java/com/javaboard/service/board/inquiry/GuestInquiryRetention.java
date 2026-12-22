package com.javaboard.service.board.inquiry;

import com.javaboard.service.system.JobLabel;
import com.javaboard.domain.board.Board;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.service.board.ArticleService;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.board.skin.GuestInquiryBoardSkin;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * Deletes the 상담 문의 ({@link GuestInquiryBoardSkin}) older than their board's 보관 일수 with their comments: the
 * names and contacts are kept only as long as the board says. Only posts sent through the inquiry form (they carry the
 * consent record) are deleted: a board changed to this skin keeps the posts it already had. Each post goes in its own transaction
 * ({@link ArticleService#purge}), a hundred at a time.
 */
@Component
public class GuestInquiryRetention {

    private static final Logger log = LoggerFactory.getLogger(GuestInquiryRetention.class);
    private static final int BATCH = 100;

    private final BoardRepository boards;
    private final ArticleRepository articles;
    private final ArticleService articleService;
    private final BoardSkins skins;

    public GuestInquiryRetention(BoardRepository boards, ArticleRepository articles, ArticleService articleService,
                                 BoardSkins skins) {
        this.boards = boards;
        this.articles = articles;
        this.articleService = articleService;
        this.skins = skins;
    }

    @JobLabel("비회원 문의 글 보관 기간 정리")
    @Scheduled(fixedDelayString = "${javaboard.inquiry.cleanup-interval:6h}")
    public void removeExpired() {
        for (var board : boards.findBySkin(GuestInquiryBoardSkin.ID)) {
            try {
                removeExpired(board, Instant.now());
            } catch (RuntimeException e) {
                log.warn("Could not remove old inquiries of board {}: {}", board.getId(), e.toString());
            }
        }
    }

    /** Deletes the board's inquiries written before its retention reaching back from {@code now}; returns how many. */
    public int removeExpired(Board board, Instant now) {
        var days = skins.of(board.getSkin()).optionValues(board).number(GuestInquiryBoardSkin.RETENTION_DAYS);
        var before = now.minus(Duration.ofDays(days));
        int removed = 0;
        while (true) {
            var expired = articles.findInquiriesBefore(board, before, GuestInquiryBoardSkin.CONSENT_PREFIX,
                    PageRequest.of(0, BATCH));
            for (var article : expired) {
                articleService.purge(board, article);
            }
            removed += expired.size();
            if (expired.size() < BATCH) {
                return removed;
            }
        }
    }
}
