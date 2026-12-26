package com.javaboard.service.market;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleForm;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.board.CategoryField;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.ArticleService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.BoardCategories;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * Puts a closed 중고장터 post up again (다시 올리기): its author gets the new post form with the old post's title, text,
 * pictures and files, and what they send is a new post like any other (limits, notifications, audit), at the price of
 * {@link MarketRelistPoints}. The old post stays closed. When it may be done is {@link MarketRelists}.
 */
@Service
public class MarketRelisting {

    private final ArticleQueryService articles;
    private final ArticleService writing;
    private final MarketBoardSkin skin;
    private final BoardCategories categories;
    private final MarketRelistPoints points;

    public MarketRelisting(ArticleQueryService articles, ArticleService writing, MarketBoardSkin skin,
                           BoardCategories categories, MarketRelistPoints points) {
        this.articles = articles;
        this.writing = writing;
        this.skin = skin;
        this.categories = categories;
        this.points = points;
    }

    /** The form to put the post up again with; refused when it is not the member's or not to be put up again now. */
    @Transactional(readOnly = true)
    public ArticleForm form(Board board, Long articleId, Long memberId) {
        requireMarket(board);
        var old = articles.find(board, articleId);
        require(board, old, memberId);
        var form = new ArticleForm(old.getTitle(), old.getContent(), false);
        form.getExtras().put(CategoryField.NAME, categories.nameOf(board, old).orElse(""));
        form.startFrom(articleId);
        return form;
    }

    /** What the form page says above the form. */
    public String note(Board board) {
        return "지난 글의 제목·내용·사진을 가져왔습니다. 고칠 것만 고쳐 올리세요." + points.note(board);
    }

    /** Writes the new post and notes it on the old one, which is locked so it is put up again once. Returns its id. */
    @Transactional
    public Long relist(Board board, Long articleId, Long memberId, ArticleForm form, BoardPermissions permissions) {
        requireMarket(board);
        var old = articles.lock(board, articleId);
        require(board, old, memberId);
        form.startFrom(articleId);
        var id = writing.write(board, memberId, form, permissions);
        old.useExtras(old.getExtras().with(Map.of(MarketRelists.RELISTED, String.valueOf(id))));
        return id;
    }

    private static void requireMarket(Board board) {
        if (!MarketBoardSkin.ID.equals(board.getSkin())) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "게시판을 찾을 수 없습니다.");
        }
    }

    private void require(Board board, Article old, Long memberId) {
        BoardAccess.require(old.isWrittenBy(memberId), "직접 쓴 글만 다시 올릴 수 있습니다.");
        var relist = skin.relist(board, old);
        if (!relist.now()) {
            throw new BusinessException(HttpStatus.CONFLICT, relist.refusal());
        }
    }
}
