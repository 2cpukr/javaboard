package com.javaboard.service.qna;

import com.javaboard.service.board.comment.CommentQueryService;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.board.skin.BoardSkin;
import com.javaboard.service.board.skin.SkinField;
import com.javaboard.service.board.skin.SkinOption;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleExtras;
import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ExtraColumn;
import com.javaboard.dto.board.RewardBox;
import com.javaboard.dto.board.RowBadge;
import com.javaboard.service.point.PointSettings;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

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
    /** Days after asking from which a chosen answer is paid nothing (0: always paid; user decision 2026-12-28). */
    public static final String PAID_DAYS = "paidDays";
    /** How much of the reward its author gets back when the question is deleted (user decision 2026-12-28). */
    public static final String REFUND_PERCENT = "refundPercent";

    private static final SkinField REWARD_FIELD = SkinField.number("reward", "채택 포인트", REWARD).counted("P");

    private final PointSettings points;
    private final CommentQueryService comments;
    private final DisplayTime displayTime;

    public QnaBoardSkin(PointSettings points, CommentQueryService comments, DisplayTime displayTime) {
        this.displayTime = displayTime;
        this.points = points;
        this.comments = comments;
    }

    /**
     * A question's state on its page, for the comments' 채택 buttons and mark.
     *
     * @param reward     what a chosen answer brings, or brought; 0 once the time for it is over
     * @param note       beside the reward: the last day for it, or that the time is over ({@code null} for none)
     * @param overReward the reward nobody gets any more, 0 while it can be had
     * @param chooseNote what the asker is told before choosing an answer that is paid nothing, else {@code null}
     */
    public record Question(long reward, Long chosenId, boolean asker, int feePercent, long payout, String note,
                           long overReward, String chooseNote) {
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
        long days = values.number(PAID_DAYS);
        long back = values.number(REFUND_PERCENT);
        return List.of(REWARD_FIELD.range(min, Math.max(min, values.number(MAX_REWARD))).explained(
                (fee > 0 ? "수수료 " + fee + "%를 뺀 포인트를 드립니다." : "채택된 회원에게 포인트를 모두 드립니다.")
                        + (days > 0 ? "\n질문한 지 " + days + "일이 지나 채택하면 드리지 않습니다." : "")
                        + (back > 0 ? "\n댓글이 달리면 바꿀 수 없고, 그 전에 지우면 " + (back == 100 ? "모두" : back + "%를") + " 돌려받습니다."
                        : "\n댓글이 달리면 바꿀 수 없고, 질문을 지워도 돌려받을 수 없습니다.")));
    }

    /** Only a question carries a reward; a reply (an answer post) has no reward field. */
    @Override
    public List<SkinField> fields(Board board, boolean firstPost) {
        return firstPost ? fields(board) : List.of();
    }

    @Override
    public Set<String> pointFields() {
        return Set.of(REWARD_FIELD.name());
    }

    @Override
    public List<SkinOption> options() {
        return List.of(
                SkinOption.number(FEE_PERCENT, "채택 수수료(%)", 0, 100, 10),
                SkinOption.number(MIN_REWARD, "최소 포인트", 1, 1_000_000, 10),
                SkinOption.number(MAX_REWARD, "최대 포인트", 1, 1_000_000, 10_000),
                SkinOption.number(PAID_DAYS, "채택 포인트 기간(일, 0이면 제한 없음)", 0, 3650, 365),
                SkinOption.number(REFUND_PERCENT, "질문 삭제 시 돌려주는 비율(%)", 0, 100, 90));
    }

    @Override
    public Map<Long, RowBadge> badges(Board board, List<? extends ArticleHead> posts) {
        var badges = new HashMap<Long, RowBadge>();
        int fee = feePercent(board);
        long days = paidDays(board);
        boolean pointsOn = points.enabled();
        for (var article : posts) {
            badge(article, fee, days, pointsOn).ifPresent(badge -> badges.put(article.getId(), badge));
        }
        return badges;
    }

    /** Where the question's own page has the box (user decision 2026-12-27). */
    @Override
    public String rewardColumn(Board board) {
        return points.enabled() ? "포인트" : "채택";
    }

    /** What the asker put up, never what is left of it after the fee: that puts answerers off (user decision 2026-12-27). */
    @Override
    public Optional<RewardBox> rewardBox(Board board, ArticleHead article) {
        if (!pays(article, feePercent(board), points.enabled())) {
            return Optional.empty();
        }
        boolean done = chosen(article) != null;
        long days = paidDays(board);
        boolean over = over(article, days);
        return Optional.of(new RewardBox(REWARD_FIELD.label(), done || over ? null : "채택 되면", reward(article),
                note(article, days), done || over));
    }

    @Override
    public Map<String, Object> postExtras(Board board, Article article, Long viewerId) {
        long put = reward(article);
        int fee = feePercent(board);
        long days = paidDays(board);
        boolean asker = article.isWrittenBy(viewerId);
        boolean over = over(article, days);
        long reward = over ? 0 : put;
        boolean pays = pays(article, fee, points.enabled());
        var extras = new HashMap<String, Object>();
        extras.put("question", new Question(reward, chosen(article), asker, fee, payout(reward, fee),
                pays ? note(article, days) : null, over ? put : 0,
                pays && over ? "질문한 지 " + days + "일이 지나 채택해도 포인트는 지급되지 않습니다." : null));
        // Once someone answered the author can no longer delete it.
        if (asker && put > 0 && chosen(article) == null
                && !comments.answered(board.getId(), List.of(article.getId())).contains(article.getId())) {
            extras.put(DELETION_NOTE, deletionNote(put, (int) optionValues(board).number(REFUND_PERCENT)));
        }
        return extras;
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

    static String deletionNote(long reward, int percent) {
        long back = share(reward, percent);
        return back == reward ? String.format("채택 포인트 %,d점을 돌려받습니다.", reward)
                : back > 0 ? String.format("채택 포인트 %,d점 중 %,d점을 돌려받습니다.", reward, back)
                : String.format("채택 포인트 %,d점은 돌려받지 못합니다.", reward);
    }

    long paidDays(Board board) {
        return optionValues(board).number(PAID_DAYS);
    }

    int refundPercent(Board board) {
        return (int) optionValues(board).number(REFUND_PERCENT);
    }

    /** Whether the last day to be paid for an answer went by before one was chosen. */
    boolean over(ArticleHead article, long days) {
        return chosen(article) == null && days > 0 && !Instant.now().isBefore(paidUntil(article, days));
    }

    /** The end of the last day, so that the day on the page is all of it. */
    private Instant paidUntil(ArticleHead article, long days) {
        return displayTime.endOf(LocalDate.parse(displayTime.formatDate(article.getCreatedAt())).plusDays(days));
    }

    /** The last day, always (user decision 2026-12-28), or "기간 지남"; {@code null} once chosen or without a limit. */
    private String note(ArticleHead article, long days) {
        if (chosen(article) != null || days == 0) {
            return null;
        }
        return over(article, days) ? "기간 지남" : displayTime.lastDay(paidUntil(article, days)) + "까지";
    }

    int feePercent(Board board) {
        return (int) optionValues(board).number(FEE_PERCENT);
    }

    /** What the chosen answer's author gets: the reward less the fee, rounded down. */
    public static long payout(long reward, int feePercent) {
        return share(reward, 100 - feePercent);
    }

    /** That much of the points, rounded down. */
    static long share(long points, int percent) {
        return points * percent / 100;
    }

    public static long reward(ArticleHead article) {
        return reward(article.getExtras());
    }

    static long reward(ArticleExtras extras) {
        return extras.get(REWARD) instanceof Long reward ? reward : 0;
    }

    public static Long chosen(ArticleHead article) {
        return article.getExtras().get(CHOSEN) instanceof Long chosen ? chosen : null;
    }

    /** "채택됨", or the reward as {@link #rewardBox} has it. */
    private Optional<RowBadge> badge(ArticleHead article, int fee, long days, boolean pointsOn) {
        if (chosen(article) != null) {
            return Optional.of(new RowBadge("채택됨", true));
        }
        return pays(article, fee, pointsOn) && !over(article, days) ? Optional.of(new RowBadge(String.format("%,dP", reward(article)), false))
                : Optional.empty();
    }

    /** Not while points are off, nor where the fee takes all of the reward. */
    private static boolean pays(ArticleHead article, int fee, boolean pointsOn) {
        return pointsOn && payout(reward(article), fee) > 0;
    }
}
