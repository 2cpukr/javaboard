package com.javaboard.service.market;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.javaboard.service.board.skin.AnswerNotes;
import com.javaboard.service.board.skin.BoardSkin;
import com.javaboard.service.board.skin.SkinOption;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ExtraColumn;
import com.javaboard.dto.board.PostState;
import com.javaboard.dto.board.PostStateBadge;
import com.javaboard.dto.board.RowBadge;
import com.javaboard.dto.board.SellerGroup;
import com.javaboard.repository.board.ArticleCommentRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 중고장터: posts in the basic list marked with their trade status; the author (or a board manager) switches it on the
 * post's page (service/board/market). 보류 pauses the trade; 완료 and 미판매 end it for good: the post turns secret,
 * seen only by its author, the board's managers and members who commented on it
 * ({@link MarketTrades}; docs/FEATURES.md "중고장터 boards").
 * A post may be put up again as a new one ({@link MarketRelisting}), and lists narrow to the posts on sale.
 * The status is the post's {@link #STATUS} column, which the form never sets.
 */
@Component
@Order(70)
public class MarketBoardSkin implements BoardSkin {

    public static final String ID = "market";
    public static final ExtraColumn STATUS = ExtraColumn.TEXT_1;
    /** What putting a post up again takes, as a share of a new post's points. */
    public static final String RELIST_PERCENT = "relistPercent";
    /** Days from writing a post until it may be put up again; 0: at once. */
    public static final String RELIST_DAYS = "relistDays";
    /** The member group that alone may put posts up again, those still on sale too; 0: nobody. */
    public static final String RELIST_GROUP = "relistGroup";

    /** What ending a trade gives back to those who may not put posts up again, as a share of what the post took. */
    public static final String REFUND_PERCENT = "refundPercent";

    private static final List<PostState> STATES = List.of(
            new PostState("selling", MarketStatus.SELLING.label(), STATUS, Set.of(MarketStatus.SELLING.name()), true),
            new PostState("hold", MarketStatus.HOLD.label(), STATUS, Set.of(MarketStatus.HOLD.name()), false),
            new PostState("closed", "끝남", STATUS, Set.of(MarketStatus.SOLD.name(), MarketStatus.UNSOLD.name(), MarketStatus.RELISTED.name()), false));

    private final ArticleCommentRepository comments;
    private final MarketRelists relists;
    private final MarketRules rules;
    private final MarketRefunds refunds;
    /** Asked for when needed: a site's links may hang on this skin. */
    private final ObjectProvider<TradeLinks> links;

    public MarketBoardSkin(ArticleCommentRepository comments, MarketRelists relists,
                           MarketRules rules, MarketRefunds refunds, ObjectProvider<TradeLinks> links) {
        this.links = links;
        this.refunds = refunds;
        this.rules = rules;
        this.relists = relists;
        this.comments = comments;
    }

    /**
     * A trade on its page: its status, whether the viewer wrote it, whether
     * its seller has counts to ask for ({@code counted}, {@link MarketSales}; not one of the board's seller group, nor
     * once the seller is gone) and what the seller may do to put it
     * up again (the others: the post it was put up again as), with the board's rules for the viewer ({@link MarketRules})
     * and what ending the trade asks first, with the points it gives the seller back, and a site's own links for the seller ({@link TradeLinks}, web only).
     */
    public record Trade(MarketStatus status, boolean seller, boolean counted, MarketRelists.Relist relist,
                        List<String> rules, String closingQuestion,
                        @JsonIgnore List<TradeLinks.TradeLink> links) {

        /** The states an open trade may be switched between, in the order they are shown. */
        public List<MarketStatus> choices() {
            return List.of(MarketStatus.SELLING, MarketStatus.HOLD, MarketStatus.SOLD, MarketStatus.UNSOLD);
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
    public String description() {
        return "가격과 거래 상태가 있는 판매 글";
    }

    @Override
    public String listFragment() {
        return "board/skins/basic :: list";
    }

    @Override
    public List<SkinOption> options() {
        return List.of(SkinOption.number(REFUND_PERCENT, "끝낼 때 돌려줄 포인트(낸 포인트의 %)", 0, 100, 20),
                SkinOption.number(RELIST_PERCENT, "끌어 올리기 포인트(새 글의 %)", 0, 1000, 100),
                SkinOption.number(RELIST_DAYS, "끌어 올리기 간격(일)", 0, 365, 0),
                SkinOption.group(RELIST_GROUP, "끌어 올릴 수 있는 회원그룹", "없음",
                        "고른 그룹의 회원만 끌어 올릴 수 있고, 끌어 올리면 지난 글은 비밀글로 닫힙니다. 이 회원은 끝낼 때 포인트를 돌려받지 않습니다."));
    }

    @Override
    public Map<Long, RowBadge> badges(Board board, List<? extends ArticleHead> posts) {
        var badges = new HashMap<Long, RowBadge>();
        for (var article : posts) {
            var status = status(article);
            if (status != MarketStatus.SELLING) {
                badges.put(article.getId(), new RowBadge(status.label(), status.closed(), status.letter()));
            }
        }
        return badges;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> postExtras(Board board, Article article, Long viewerId) {
        boolean seller = article.isWrittenBy(viewerId);
        var status = status(article);
        var relist = seller ? relist(board, article) : relists.again(article);
        return Map.of("trade", new Trade(status, seller,
                article.getAuthorId() != null && !isDealer(board, article.getAuthorId()), relist,
                rules.of(board, seller, seller ? refundPercent(board, viewerId) : 0, viewerId != null),
                closingQuestion(seller && !status.closed() ? refunds.of(article, refundPercent(board, viewerId)) : 0),
                seller && !status.closed() ? links.orderedStream().flatMap(more -> more.of(board, article).stream()).toList() : List.of()));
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

    /** Those who alone put posts up again (relistGroup), so that theirs do not crowd out the others' (user decision 2026-12-30). */
    @Override
    public SellerGroup sellerGroup(Board board) {
        var group = rule(board).group();
        return group == 0 ? null : new SellerGroup(group);
    }

    @Override
    public boolean hasSellers() {
        return true;
    }

    @Override
    public AnswerNotes answerNotes() {
        return new AnswerNotes("찾은 판매글의 값과 상태를 AI가 읽고 견주어 줍니다.", "틀릴 수 있으니 사기 전에 판매글을 확인하세요.");
    }

    @Override
    public PostStateBadge stateBadge(ArticleHead article) {
        var status = status(article);
        return new PostStateBadge(status.label(), status.closed() ? PostStateBadge.Tone.OVER
                : status == MarketStatus.HOLD ? PostStateBadge.Tone.PAUSED : PostStateBadge.Tone.OPEN);
    }

    @Override
    public Set<Long> relistable(Board board, List<? extends ArticleHead> posts) {
        return relists.open(posts, rule(board));
    }

    MarketRelists.Relist relist(Board board, ArticleHead article) {
        return relists.of(article, rule(board));
    }

    /** Whether the member is of the group the board names as its sellers; nobody where it names none. */
    boolean isDealer(Board board, Long memberId) {
        return relists.allows(rule(board), memberId);
    }

    /** What a member gets back of a post's price for ending its trade; those who may put it up again nothing. */
    long refundPercent(Board board, Long memberId) {
        return isDealer(board, memberId) ? 0 : optionValues(board).number(REFUND_PERCENT);
    }

    private static String closingQuestion(long refund) {
        return "거래를 끝낼까요? 되돌릴 수 없습니다. 글이 닫혀 글쓴이, 댓글을 단 회원, 관리자만 볼 수 있습니다."
                + " 아직 거래 중이면 보류를 쓰세요."
                + (refund > 0 ? String.format(" 끝내면 %,d점을 돌려받습니다.", refund) : "");
    }

    private MarketRelists.Rule rule(Board board) {
        var values = optionValues(board);
        return new MarketRelists.Rule(values.number(RELIST_DAYS), values.number(RELIST_GROUP));
    }

    @Override
    public String endedNotice(ArticleHead article) {
        var status = status(article);
        if (status == MarketStatus.RELISTED) {
            return "끌어 올려서 닫힌 글입니다.";
        }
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
}
