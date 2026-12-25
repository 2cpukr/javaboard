package com.javaboard.dto.app;

import com.javaboard.service.board.ArticleQueryService.RecentArticle;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** The home page for the app: the newest posts, the popular posts and each board's newest post for its board tab. */
@Schema(description = "첫 화면: 최근 글, 인기글, 게시판마다 가장 새 글")
public record AppHomeView(
        @Schema(description = "목록을 볼 수 있는 게시판의 최근 글. 그다음 글은 GET /api/v1/recent") List<RecentArticle> recent,
        @Schema(description = "인기글") List<RecentArticle> popular,
        @Schema(description = "게시판마다 가장 새 글 하나, 메뉴 순서(앱의 게시판 탭). 글이 없는 게시판과 내 글만 보이는 게시판(1:1 문의)은 빠짐")
        List<RecentArticle> newest) {
}
