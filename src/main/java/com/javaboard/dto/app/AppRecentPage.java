package com.javaboard.dto.app;

import com.javaboard.service.board.ArticleQueryService.RecentArticle;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** One page of 최근 게시글 for the app (the web's /recent): the posts of every board the viewer may list, newest first. */
@Schema(description = "최근 게시글 한 페이지")
public record AppRecentPage(
        @Schema(description = "첫 화면의 recent와 같은 모양. 새 글이 올라오면 다음 쪽 앞에 받은 글이 다시 올 수 있음(글 id로 거름)")
        List<RecentArticle> rows, int page, int totalPages) {
}
