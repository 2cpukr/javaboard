package com.javaboard.service.board.skin;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleRow;
import com.javaboard.service.board.ArticleThumbnails;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * The newest posts as picture cards in two columns: each post's first picture ({@link ArticleThumbnails}) and title.
 * Pictures are shown only to those who may read the posts (their addresses need it).
 */
@Component
@Order(20)
class GalleryLatestSkin implements LatestSkin {

    private final ArticleThumbnails thumbnails;

    GalleryLatestSkin(ArticleThumbnails thumbnails) {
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
        return "최근 글 네 개를 사진과 함께";
    }

    @Override
    public String widgetFragment() {
        return "board/latest/gallery :: widget";
    }

    @Override
    public int posts() {
        return 4;
    }

    @Override
    public Map<String, Object> widgetExtras(Board board, List<ArticleRow> rows, boolean canRead) {
        return Map.of("thumbnails", canRead ? thumbnails.of(board, rows.stream().filter(row -> !row.secret()).map(ArticleRow::id).toList()) : Map.of());
    }
}
