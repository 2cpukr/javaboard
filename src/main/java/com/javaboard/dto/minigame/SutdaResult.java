package com.javaboard.dto.minigame;

/**
 * One finished round of 섯다: both hands, how it ended, all the points the member had put in ({@code bet}), what came
 * back and the points of one side alone, for the next round's form.
 */
public record SutdaResult(SutdaHand mine, SutdaHand computers, Outcome outcome, long bet, long payout, long stake)
        implements java.io.Serializable {

    public enum Outcome { WON, DREW, LOST, FOLDED }

    public boolean won() {
        return outcome == Outcome.WON;
    }

    /** The computer's hand is the better one, or the member gave up theirs. */
    public boolean lost() {
        return outcome == Outcome.LOST || outcome == Outcome.FOLDED;
    }

    /** What happened, in one line. */
    public String text() {
        return switch (outcome) {
            case WON -> "이겼어요! %,d점을 받았어요.".formatted(payout);
            case DREW -> "비겼어요. %,d점을 돌려받았어요.".formatted(payout);
            case LOST -> "졌어요. %,d점을 잃었어요.".formatted(bet);
            case FOLDED -> "죽었어요. %,d점을 잃었어요.".formatted(bet);
        };
    }
}
