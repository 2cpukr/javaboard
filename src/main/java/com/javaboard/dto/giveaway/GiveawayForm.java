package com.javaboard.dto.giveaway;

import com.javaboard.domain.giveaway.GiveawayMethod;
import com.javaboard.dto.common.ShownValues;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * The giveaway form (web and app). Times are {@code yyyy-MM-ddTHH:mm} in the service time zone; an empty start means
 * now. The {@code min*} conditions are optional each, but at least one is required; empty means none. A ladder
 * (사다리) takes {@code winners} entrants and the author's results, one per line; the places left are {@link #MISS}.
 * {@code shown} is the mark of the values an edit started from ({@link ShownValues}).
 */
public class GiveawayForm {

    public static final int MAX_WINNERS = 100;
    public static final long MAX_POINTS = 1_000_000;

    /** A ladder's lanes: enough to read on a phone. */
    public static final int MIN_LANES = 2;
    public static final int MAX_LANES = 10;
    /** What a ladder's place without a result of the author's gives. */
    public static final String MISS = "꽝";
    /** The entrants a new ladder's form starts with. */
    public static final int FIRST_LANES = 5;
    /** The winners a new giveaway's form starts with, first come and random, and what a winner of the first pays. */
    public static final int FIRST_COME_WINNERS = 2;
    public static final int RANDOM_WINNERS = 1;
    private static final long FIRST_COME_COST = 10;

    @NotNull(message = "추첨 방식을 선택하세요.")
    private GiveawayMethod method = GiveawayMethod.FIRST_COME;

    @NotNull(message = "인원을 입력하세요.")
    @Min(value = 1, message = "인원은 1명 이상이어야 합니다.")
    @Max(value = MAX_WINNERS, message = "인원은 " + MAX_WINNERS + "명 이하로 입력하세요.")
    private Integer winners = 1;

    private String startsAt;

    private String endsAt;

    @Min(value = 0, message = "차감 포인트는 0 이상이어야 합니다.")
    @Max(value = MAX_POINTS, message = "차감 포인트가 너무 큽니다.")
    private Long costPoints = 0L;

    @com.javaboard.service.wordfilter.NoBannedWords
    private String ladderResults;

    @Min(value = 1, message = "가입 일수는 1 이상으로 입력하세요.")
    @Max(value = 3650, message = "가입 일수는 3650 이하로 입력하세요.")
    private Integer minJoinDays;

    @Min(value = 1, message = "포인트 조건은 1 이상으로 입력하세요.")
    @Max(value = MAX_POINTS, message = "포인트 조건이 너무 큽니다.")
    private Long minPoints;

    @Min(value = 1, message = "게시글 수 조건은 1 이상으로 입력하세요.")
    @Max(value = 100_000, message = "게시글 수 조건이 너무 큽니다.")
    private Integer minArticles;

    @Min(value = 1, message = "댓글 수 조건은 1 이상으로 입력하세요.")
    @Max(value = 100_000, message = "댓글 수 조건이 너무 큽니다.")
    private Integer minComments;

    private String shown;

    /**
     * A new giveaway's form, at first come, with the values it starts with (user decision 2026-12-30). Not the fields'
     * own values: a condition left out of what is sent is none.
     */
    public static GiveawayForm fresh(long maxCost) {
        var form = new GiveawayForm();
        form.winners = FIRST_COME_WINNERS;
        form.costPoints = Math.min(FIRST_COME_COST, maxCost);
        form.minJoinDays = 7;
        form.minPoints = 1L;
        form.minArticles = 1;
        form.minComments = 1;
        return form;
    }

    public boolean isLadder() { return method == GiveawayMethod.LADDER; }

    /** The mark of these values, for {@code shown}. */
    public String mark() {
        return ShownValues.mark(method, winners, startsAt, endsAt, costPoints, ladderResults, minJoinDays, minPoints,
                minArticles, minComments);
    }

    /** Whether the author set at least one condition. */
    public boolean hasCondition() {
        return minJoinDays != null || minPoints != null || minArticles != null || minComments != null;
    }

    public String getShown() { return shown; }
    public void setShown(String shown) { this.shown = shown; }
    public GiveawayMethod getMethod() { return method; }
    public void setMethod(GiveawayMethod method) { this.method = method; }
    public Integer getWinners() { return winners; }
    public void setWinners(Integer winners) { this.winners = winners; }
    public String getStartsAt() { return startsAt; }
    public void setStartsAt(String startsAt) { this.startsAt = startsAt; }
    public String getEndsAt() { return endsAt; }
    public void setEndsAt(String endsAt) { this.endsAt = endsAt; }
    public Long getCostPoints() { return costPoints; }
    public void setCostPoints(Long costPoints) { this.costPoints = costPoints; }
    public String getLadderResults() { return ladderResults; }
    public void setLadderResults(String ladderResults) { this.ladderResults = ladderResults; }
    public Integer getMinJoinDays() { return minJoinDays; }
    public void setMinJoinDays(Integer minJoinDays) { this.minJoinDays = minJoinDays; }
    public Long getMinPoints() { return minPoints; }
    public void setMinPoints(Long minPoints) { this.minPoints = minPoints; }
    public Integer getMinArticles() { return minArticles; }
    public void setMinArticles(Integer minArticles) { this.minArticles = minArticles; }
    public Integer getMinComments() { return minComments; }
    public void setMinComments(Integer minComments) { this.minComments = minComments; }
}
