package com.javaboard.dto.app;

import com.javaboard.dto.board.ArticleRow;
import com.javaboard.service.board.ArticleQueryService.RecentArticle;
import com.javaboard.service.board.home.BoardHomeService;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** The home page for the app: the newest posts, the popular posts and the board widgets, without the web's template parts. */
@Schema(description = "첫 화면: 최근 글, 인기글, 게시판별 최근 글")
public record AppHomeView(
        @Schema(description = "읽을 수 있는 게시판의 최근 글") List<RecentArticle> recent,
        @Schema(description = "인기글") List<RecentArticle> popular,
        @Schema(description = "게시판 그룹마다 앱 설정의 게시판(비우면 웹 첫 화면의 게시판)과 그 최근 글(앱 설정 수만큼)") List<Group> groups) {

    public record Group(String groupName, List<Board> boards) {
    }

    public record Board(String code, String name, List<ArticleRow> articles) {
    }

    public static AppHomeView of(BoardHomeService.Home home) {
        return new AppHomeView(home.recent(), home.popular(), home.groups().stream()
                .map(group -> new Group(group.groupName(), group.widgets().stream()
                        .map(widget -> new Board(widget.board().code(), widget.board().name(), widget.articles()))
                        .toList()))
                .toList());
    }
}
