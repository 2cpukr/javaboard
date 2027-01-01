package com.javaboard.service.market;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleForm;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.board.CategoryField;
import com.javaboard.dto.point.WriteCost;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.ArticleService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.BoardCategories;
import com.javaboard.service.point.WritePayment;
import com.javaboard.service.point.WritePoints;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Puts a 중고장터 post up again (끌어 올리기): its author gets the new post form with the old post's title, text,
 * pictures and files, and what they send is a new post like any other (limits, notifications, audit), at the price of
 * {@link MarketRelistPoints}. The old post stays closed, or closes then if it was still open
 * ({@link MarketTrades#relisted}). Who may do it when is {@link MarketRelists}.
 */
@Service
public class MarketRelisting {

    private final ArticleQueryService articles;
    private final ArticleService writing;
    private final MarketBoardSkin skin;
    private final BoardCategories categories;
    private final MarketRelistPoints points;
    private final MarketTrades trades;
    private final WritePoints writePoints;

    public MarketRelisting(ArticleQueryService articles, ArticleService writing, MarketBoardSkin skin,
                           BoardCategories categories, MarketRelistPoints points, MarketTrades trades,
                           WritePoints writePoints) {
        this.writePoints = writePoints;
        this.trades = trades;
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

    /** The one line the web's form says above the title, empty for none; what it takes stands beside its button when a {@link WritePayment} says so. */
    @Transactional(readOnly = true)
    public String note(Board board, Long articleId, Long memberId) {
        return ((open(board, articleId) ? "끌어 올리면 지난 글은 닫히고 되돌릴 수 없습니다." : "")
                + (cost(board, articleId, memberId).isPresent() ? "" : points.note(board))).strip();
    }

    /** What the app's form says above it, with what it takes. */
    @Transactional(readOnly = true)
    public String fullNote(Board board, Long articleId, Long memberId) {
        return about(board, articleId) + cost(board, articleId, memberId).map(cost -> " " + cost.text())
                .orElseGet(() -> points.note(board));
    }

    private Optional<WriteCost> cost(Board board, Long articleId, Long memberId) {
        var form = new ArticleForm();
        form.startFrom(articleId);
        return writePoints.note(board, memberId, form);
    }

    private String about(Board board, Long articleId) {
        return "지난 글의 제목·내용·사진을 가져왔습니다. 고칠 것만 고쳐 올리세요."
                + (open(board, articleId) ? " 끌어 올리면 지난 글은 비밀글이 되어 글쓴이, 댓글을 단 회원, 관리자만 볼 수 있고, 되돌릴 수 없습니다." : "");
    }

    /** Whether the old post is closed by putting it up again, not closed already. */
    private boolean open(Board board, Long articleId) {
        return !MarketBoardSkin.status(articles.find(board, articleId)).closed();
    }

    /** Writes the new post and notes it on the old one, which is locked so it is put up again once. Returns its id. */
    @Transactional
    public Long relist(Board board, Long articleId, Long memberId, ArticleForm form, BoardPermissions permissions) {
        requireMarket(board);
        var old = articles.lock(board, articleId);
        require(board, old, memberId);
        form.startFrom(articleId);
        var id = writing.write(board, memberId, form, permissions);
        trades.relisted(board, old, memberId, id);
        return id;
    }

    private static void requireMarket(Board board) {
        if (!MarketBoardSkin.ID.equals(board.getSkin())) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "게시판을 찾을 수 없습니다.");
        }
    }

    private void require(Board board, Article old, Long memberId) {
        BoardAccess.require(old.isWrittenBy(memberId), "직접 쓴 글만 끌어 올릴 수 있습니다.");
        BoardAccess.require(skin.isDealer(board, memberId), "이 게시판에서 정한 회원그룹만 끌어 올릴 수 있습니다.");
        var relist = skin.relist(board, old);
        if (!relist.now()) {
            throw new BusinessException(HttpStatus.CONFLICT, relist.refusal());
        }
    }
}
