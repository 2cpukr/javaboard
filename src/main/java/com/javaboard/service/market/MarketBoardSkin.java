package com.javaboard.service.market;

import com.javaboard.service.board.skin.BoardSkin;
import com.javaboard.service.board.skin.SkinOption;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ExtraColumn;
import com.javaboard.domain.point.PointReason;
import com.javaboard.dto.board.ArticleListView;
import com.javaboard.dto.board.ArticleRow;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.board.RowBadge;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.service.point.PointLedger;
import com.javaboard.service.point.PointSettings;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * 중고장터: posts in the basic list marked with their trade status; the author (or a board manager) switches it on the
 * post's page (service/board/market). 보류 pauses the trade; 완료 and 미판매 close it for good: the post turns secret,
 * seen only by its author, the board's managers and members who commented on it, and the author gets back the
 * board's share ({@link #REFUND_PERCENT}) of the points the post cost to write (docs/FEATURES.md "중고장터 boards").
 * The status is the post's {@link #STATUS} column, which the form never sets.
 */
@Component
@Order(70)
public class MarketBoardSkin implements BoardSkin {

    public static final String ID = "market";
    public static final ExtraColumn STATUS = ExtraColumn.TEXT_1;
    public static final String REFUND_PERCENT = "refundPercent";

    private final ArticleRepository articles;
    private final ArticleSummaryRepository summaries;
    private final ArticleCommentRepository comments;
    private final PointLedger ledger;
    private final PointSettings points;

    public MarketBoardSkin(ArticleRepository articles, ArticleCommentRepository comments, PointLedger ledger,
                           PointSettings points,
            ArticleSummaryRepository summaries) {
        this.summaries = summaries;
        this.articles = articles;
        this.comments = comments;
        this.ledger = ledger;
        this.points = points;
    }

    /** A trade on its page: its status, whether the viewer wrote it, and the points closing it gives back. */
    public record Trade(MarketStatus status, boolean seller, long refund) {

        /** What closing the trade asks first. */
        public String closingQuestion() {
            return "거래를 마감할까요? 글이 비밀글이 되어 글쓴이와 댓글을 단 회원만 볼 수 있고, 되돌릴 수 없습니다."
                    + (refund > 0 ? String.format(" 글쓰기 포인트 중 %,d점을 돌려받습니다.", refund) : "");
        }
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String label() {
        return "중고장터";
    }

    @Override
    public String listFragment() {
        return "board/skins/basic :: list";
    }

    @Override
    public List<SkinOption> options() {
        return List.of(SkinOption.number(REFUND_PERCENT, "마감 환급 비율(%)", 0, 100, 50));
    }

    @Override
    public Map<String, Object> listExtras(Board board, ArticleListView list, BoardPermissions permissions) {
        var ids = Stream.concat(list.notices().stream(), list.rows().stream()).map(ArticleRow::id).toList();
        var badges = new HashMap<Long, RowBadge>();
        for (var article : summaries.findAllById(ids)) {
            var status = status(article);
            if (status != MarketStatus.SELLING) {
                badges.put(article.getId(), new RowBadge(status.label(), status.closed()));
            }
        }
        return Map.of("rowBadges", badges);
    }

    /** Read in one transaction: the refund adds up the post's point history ({@link PointLedger#total}). */
    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> postExtras(Board board, Article article, Long viewerId) {
        return Map.of("trade", new Trade(status(article), article.isWrittenBy(viewerId), refund(board, article)));
    }

    @Override
    public String postFragment() {
        return "board/skins/market :: post";
    }

    /** A closed trade's commenters keep seeing it (only they could comment, as it was open then). */
    @Override
    public boolean showsSecretTo(ArticleHead article, Long viewerId) {
        return status(article).closed() && comments.hasCommented(article.getBoard().getId(), article.getId(), viewerId);
    }

    @Override
    public String suggestedSettings() {
        return "secretMode=OFF listScope=ALL usePoll=false popularEnabled=false";
    }

    public static MarketStatus status(ArticleHead article) {
        return MarketStatus.of(article.getExtras().get(STATUS));
    }

    /**
     * What closing the trade gives its author back: the board's share, rounded down, of the points writing it cost
     * (nothing when writing earned points, the post has no member author or the point system is off).
     */
    public long refund(Board board, Article article) {
        if (!points.enabled() || article.getAuthorId() == null) {
            return 0;
        }
        long cost = -ledger.total(article.getAuthorId(), PointReason.ARTICLE_WRITE, String.valueOf(article.getId()));
        return cost <= 0 ? 0 : cost * optionValues(board).number(REFUND_PERCENT) / 100;
    }
}
