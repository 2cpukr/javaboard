package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleListView;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.GlobalNotices;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.search.SearchQueries;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

/**
 * What a board's list box ({@code board/list-box :: box}) needs, for the list page and for the list under a post
 * (게시판 설정 "글 아래 목록"). The rows are summaries without the text, from the visitors' copy for visitors.
 */
@Component
public class BoardListModel {

    private final ArticleQueryService articles;
    private final SearchQueries searchQueries;
    private final GlobalNotices globalNotices;
    private final BoardSkins skins;

    public BoardListModel(ArticleQueryService articles, SearchQueries searchQueries, GlobalNotices globalNotices,
                          BoardSkins skins) {
        this.articles = articles;
        this.searchQueries = searchQueries;
        this.globalNotices = globalNotices;
        this.skins = skins;
    }

    /** Adds the list at this page and search to the model and returns it. */
    public ArticleListView add(Model model, Board board, BoardPermissions permissions, int page,
                               ArticleSearch.Field field, String q, Long viewerId, Authentication authentication) {
        var checked = searchQueries.board(field, q);
        var search = checked.search();
        model.addAttribute("searchRefusal", checked.refusal());
        var list = articles.list(board, page, search, viewerId, permissions.manage());
        model.addAttribute("list", list);
        model.addAttribute("globalNotices", globalNotices.on(board, authentication, search.active()));
        var skin = skins.of(board.getSkin());
        model.addAttribute("skinList", skin.listFragment());
        model.addAttribute("writePath", skin.writePath("/boards/" + board.getCode()));
        model.addAllAttributes(skin.listExtras(board, list, permissions));
        return list;
    }
}
