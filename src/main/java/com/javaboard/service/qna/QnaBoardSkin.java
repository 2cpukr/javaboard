package com.javaboard.service.qna;

import com.javaboard.service.board.skin.BoardSkin;
import com.javaboard.service.board.skin.SkinField;
import com.javaboard.service.board.skin.SkinOption;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ExtraColumn;
import com.javaboard.dto.board.ArticleListView;
import com.javaboard.dto.board.RewardBox;
import com.javaboard.dto.board.RowBadge;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.service.point.PointSettings;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Q&A: questions in the basic list marked with their reward or "채택됨"; the author chooses one answer (a comment by
 * another member, service/board/qna; so there are no reply posts), shown once more under the question. While the point system is on the author may put up a reward within the board's
 * settings, held from their points when the question is posted and paid to the chosen answer's author less the
 * board's fee (docs/FEATURES.md "Q&A boards"). The reward is the post's {@link #REWARD} column and the chosen comment
 * its {@link #CHOSEN} column, which the form never sets.
 */
@Component
@Order(50)
public class QnaBoardSkin implements BoardSkin {

    public static final String ID = "qna";
    public static final ExtraColumn REWARD = ExtraColumn.NUMBER_1;
    public static final ExtraColumn CHOSEN = ExtraColumn.NUMBER_2;
    public static final String FEE_PERCENT = "feePercent";
    public static final String MIN_REWARD = "minReward";
    public static final String MAX_REWARD = "maxReward";
    /** Days after which an uncommented question's reward goes back to its author (0: never; service/board/qna). */
    public static final String REFUND_DAYS = "refundDays";

    private static final SkinField REWARD_FIELD = SkinField.number("reward", "채택 포인트", REWARD);

    private final PointSettings points;
    private final ArticleRepository articles;
    private final ArticleSummaryRepository summaries;

    public QnaBoardSkin(PointSettings points, ArticleRepository articles,
            ArticleSummaryRepository summaries) {
        this.summaries = summaries;
        this.points = points;
        this.articles = articles;
    }

    /** A question's state on its page, for the comments' 채택 buttons and mark. */
    public record Question(long reward, Long chosenId, boolean asker, int feePercent, long payout) {
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String label() {
        return "Q&A";
    }

    @Override
    public String listFragment() {
        return "board/skins/basic :: list";
    }

    /** A comment is an answer: it would lock the question's reward and deletion and stop the refund. */
    @Override
    public boolean siteComments() {
        return false;
    }

    /** An answer is a comment: a reply post could be neither chosen nor paid. */
    @Override
    public boolean replyPosts() {
        return false;
    }

    @Override
    public List<SkinField> fields() {
        return List.of(REWARD_FIELD);
    }

    /** The reward only while the point system is on, within the board's smallest and largest reward. */
    @Override
    public List<SkinField> fields(Board board) {
        if (!points.enabled()) {
            return List.of();
        }
        var values = optionValues(board);
        long min = values.number(MIN_REWARD);
        long fee = values.number(FEE_PERCENT);
        return List.of(REWARD_FIELD.range(min, Math.max(min, values.number(MAX_REWARD))).explained(
                (fee > 0 ? "채택된 회원이 수수료 " + fee + "%를 제외하고 포인트를 받습니다." : "채택된 회원이 포인트를 모두 받습니다.")
                        + "\n댓글이 달리면 채택 포인트를 변경하거나 글을 삭제해서 돌려받을 수 없습니다."));
    }

    /** Only a question carries a reward; a reply (an answer post) has no reward field. */
    @Override
    public List<SkinField> fields(Board board, boolean firstPost) {
        return firstPost ? fields(board) : List.of();
    }

    @Override
    public List<SkinOption> options() {
        return List.of(
                SkinOption.number(FEE_PERCENT, "채택 수수료(%)", 0, 100, 10),
                SkinOption.number(MIN_REWARD, "최소 포인트", 1, 1_000_000, 10),
                SkinOption.number(MAX_REWARD, "최대 포인트", 1, 1_000_000, 10_000),
                SkinOption.number(REFUND_DAYS, "댓글 없는 질문 포인트 돌려주기(일, 0이면 안 돌려줌)", 0, 3650, 30));
    }

    @Override
    public Map<Long, RowBadge> rowBadges(Board board, ArticleListView list) {
        var badges = new HashMap<Long, RowBadge>();
        int fee = feePercent(board);
        boolean pays = points.enabled();
        for (var article : summaries.findAllById(list.ids())) {
            badge(article, fee, pays).ifPresent(badge -> badges.put(article.getId(), badge));
        }
        return badges;
    }

    /** Where the question's own page has the box (user decision 2026-12-27). */
    @Override
    public String rewardColumn(Board board) {
        return points.enabled() ? "포인트" : "채택";
    }

    /**
     * What a chosen answer gets, less the fee; once one is chosen, what the asker put up (the answer says what it got).
     * Not while points are off (nothing is paid) nor where the fee takes all of it.
     */
    @Override
    public Optional<RewardBox> rewardBox(Board board, ArticleHead article) {
        long reward = reward(article);
        int fee = feePercent(board);
        long payout = payout(reward, fee);
        if (payout <= 0 || !points.enabled()) {
            return Optional.empty();
        }
        return Optional.of(chosen(article) != null ? new RewardBox("채택 포인트", reward, null, true)
                : new RewardBox("채택되면", payout,
                        fee > 0 ? String.format("채택 포인트 %,dP에서 수수료 %d%%를 뺀 값", reward, fee) : null, false));
    }

    @Override
    public Map<String, Object> postExtras(Board board, Article article, Long viewerId) {
        long reward = reward(article);
        int fee = feePercent(board);
        return Map.of("question", new Question(reward, chosen(article), article.isWrittenBy(viewerId), fee,
                payout(reward, fee)));
    }

    @Override
    public String commentMarkFragment() {
        return "board/skins/qna-answer :: mark";
    }

    @Override
    public String commentActionFragment() {
        return "board/skins/qna-answer :: action";
    }

    @Override
    public Long pickedComment(ArticleHead article) {
        return chosen(article);
    }

    @Override
    public String pickedCommentFragment() {
        return "board/skins/qna-answer :: answer";
    }

    @Override
    public String suggestedSettings() {
        return "secretMode=OFF listScope=ALL usePoll=false";
    }

    private int feePercent(Board board) {
        return (int) optionValues(board).number(FEE_PERCENT);
    }

    /** What the chosen answer's author gets: the reward less the fee, rounded down. */
    public static long payout(long reward, int feePercent) {
        return reward * (100 - feePercent) / 100;
    }

    public static long reward(ArticleHead article) {
        return article.getExtras().get(REWARD) instanceof Long reward ? reward : 0;
    }

    public static Long chosen(ArticleHead article) {
        return article.getExtras().get(CHOSEN) instanceof Long chosen ? chosen : null;
    }

    /** "채택됨", or the reward; the web's box has what the answer gets, as {@link #rewardBox} does. */
    private static Optional<RowBadge> badge(ArticleHead article, int fee, boolean pays) {
        if (chosen(article) != null) {
            return Optional.of(new RowBadge("채택됨", true));
        }
        long reward = reward(article);
        long payout = payout(reward, fee);
        return reward > 0 ? Optional.of(new RowBadge(String.format("%,dP", reward), false,
                pays && payout > 0 ? String.format("%,dP", payout) : null)) : Optional.empty();
    }
}
