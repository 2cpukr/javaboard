package com.javaboard.service.market;

import com.javaboard.service.board.skin.BoardSkin;
import com.javaboard.service.board.skin.SkinOption;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ExtraColumn;
import com.javaboard.domain.point.PointReason;
import com.javaboard.dto.board.ArticleListView;
import com.javaboard.dto.board.PostState;
import com.javaboard.dto.board.PostStateBadge;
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
import java.util.Set;

/**
 * 중고장터: posts in the basic list marked with their trade status; the author (or a board manager) switches it on the
 * post's page (service/board/market). 보류 pauses the trade; 완료 and 미판매 close it for good: the post turns secret,
 * seen only by its author, the board's managers and members who commented on it, and the author gets back the
 * board's share ({@link #REFUND_PERCENT}) of the points the post cost to write (docs/FEATURES.md "중고장터 boards").
 * A closed post may be put up again as a new one ({@link MarketRelisting}), and lists narrow to the posts on sale.
 * The status is the post's {@link #STATUS} column, which the form never sets.
 */
@Component
@Order(70)
public class MarketBoardSkin implements BoardSkin {

    public static final String ID = "market";
    public static final ExtraColumn STATUS = ExtraColumn.TEXT_1;
    public static final String REFUND_PERCENT = "refundPercent";
    /** What putting a closed post up again takes, as a share of a new post's points. */
    public static final String RELIST_PERCENT = "relistPercent";
    /** Days from writing a post until it may be put up again; 0: at once. */
    public static final String RELIST_DAYS = "relistDays";

    private static final List<PostState> STATES = List.of(
            new PostState("selling", MarketStatus.SELLING.label(), STATUS, Set.of(MarketStatus.SELLING.name()), true),
            new PostState("hold", MarketStatus.HOLD.label(), STATUS, Set.of(MarketStatus.HOLD.name()), false),
            new PostState("closed", "끝남", STATUS, Set.of(MarketStatus.SOLD.name(), MarketStatus.UNSOLD.name()), false));

    private final ArticleRepository articles;
    private final ArticleSummaryRepository summaries;
    private final ArticleCommentRepository comments;
    private final PointLedger ledger;
    private final PointSettings points;
    private final MarketRelists relists;

    public MarketBoardSkin(ArticleRepository articles, ArticleCommentRepository comments, PointLedger ledger,
                           PointSettings points, ArticleSummaryRepository summaries, MarketRelists relists) {
        this.relists = relists;
        this.summaries = summaries;
        this.articles = articles;
        this.comments = comments;
        this.ledger = ledger;
        this.points = points;
    }

    /**
     * A trade on its page: its status, whether the viewer wrote it, the points closing it gives back, how many trades
     * its seller marked 완료 on this board ({@code null} once the seller is gone) and what the seller may do to put it
     * up again.
     */
    public record Trade(MarketStatus status, boolean seller, long refund, Long completed, MarketRelists.Relist relist) {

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
        return List.of(SkinOption.number(REFUND_PERCENT, "마감 환급 비율(%)", 0, 100, 50),
                SkinOption.number(RELIST_PERCENT, "재등록 포인트(새 글의 %)", 0, 1000, 100),
                SkinOption.number(RELIST_DAYS, "재등록 간격(일)", 0, 365, 0));
    }

    @Override
    public Map<Long, RowBadge> rowBadges(Board board, ArticleListView list) {
        var badges = new HashMap<Long, RowBadge>();
        for (var article : summaries.findAllById(list.ids())) {
            var status = status(article);
            if (status != MarketStatus.SELLING) {
                badges.put(article.getId(), new RowBadge(status.label(), status.closed()));
            }
        }
        return badges;
    }

    /** Read in one transaction: the refund adds up the post's point history ({@link PointLedger#total}). */
    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> postExtras(Board board, Article article, Long viewerId) {
        boolean seller = article.isWrittenBy(viewerId);
        var completed = article.getAuthorId() == null ? null
                : summaries.countByStatus(board.getId(), article.getAuthorId(), MarketStatus.SOLD.name());
        return Map.of("trade", new Trade(status(article), seller, refund(board, article), completed,
                seller ? relist(board, article) : MarketRelists.Relist.NONE));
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
    public List<PostState> states() {
        return STATES;
    }

    @Override
    public PostStateBadge stateBadge(ArticleHead article) {
        var status = status(article);
        return new PostStateBadge(status.label(), status.closed() ? PostStateBadge.Tone.OVER
                : status == MarketStatus.HOLD ? PostStateBadge.Tone.PAUSED : PostStateBadge.Tone.OPEN);
    }

    @Override
    public Set<Long> relistable(Board board, List<? extends ArticleHead> posts) {
        return relists.open(posts, optionValues(board).number(RELIST_DAYS));
    }

    MarketRelists.Relist relist(Board board, ArticleHead article) {
        return relists.of(article, optionValues(board).number(RELIST_DAYS));
    }

    @Override
    public String endedNotice(ArticleHead article) {
        var status = status(article);
        return status.closed() ? "거래가 끝난 글입니다. (" + status.label() + ")" : null;
    }

    @Override
    public boolean messagesNamePost() {
        return true;
    }

    @Override
    public boolean namesBesideIcons() {
        return true;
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
