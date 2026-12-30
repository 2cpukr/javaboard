package com.javaboard.service.board.skin;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleListView;
import com.javaboard.dto.board.ArticleRow;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.service.board.ArticleThumbnails;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Picture cards: each post's first picture ({@link ArticleThumbnails}), title, comments, author and date; notices
 * stay text lines above. Pictures are shown only to those who may read the posts (their addresses need it).
 */
@Component
@Order(20)
class GalleryBoardSkin implements BoardSkin {

    private final ArticleThumbnails thumbnails;

    GalleryBoardSkin(ArticleThumbnails thumbnails) {
        this.thumbnails = thumbnails;
    }

    @Override
    public String id() {
        return "gallery";
    }

    @Override
    public String label() {
        return "갤러리";
    }

    @Override
    public String description() {
        return "사진을 크게 늘어놓는 목록";
    }

    @Override
    public String listFragment() {
        return "board/skins/gallery :: list";
    }

    @Override
    public Map<String, Object> listExtras(Board board, ArticleListView list, BoardPermissions permissions) {
        return Map.of("thumbnails", pictures(board, list, permissions));
    }

    @Override
    public Map<Long, String> pictures(Board board, ArticleListView list, BoardPermissions permissions) {
        if (!permissions.read()) {
            return Map.of();
        }
        return list.pictures() != null ? list.pictures() : pictures(board, list);
    }

    @Override
    public ArticleListView forVisitors(Board board, ArticleListView list) {
        return list.withPictures(pictures(board, list));
    }

    private Map<Long, String> pictures(Board board, ArticleListView list) {
        return thumbnails.of(board, list.rows().stream().filter(row -> !row.secret()).map(ArticleRow::id).toList());
    }
}
