package com.javaboard.domain.giveaway;

/** How a giveaway picks its winners. */
public enum GiveawayMethod {
    /** The first applicants win; it closes as soon as it is full. */
    FIRST_COME("선착순"),
    /** Winners are drawn at random from the applicants when it ends. */
    RANDOM("추첨"),
    /** 사다리 타기: every entrant gets one of the author's results by a ladder the server draws (no points). */
    LADDER("사다리 타기");

    private final String label;

    GiveawayMethod(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** Whether it is drawn as soon as it is full (first come, and a ladder with every lane taken). */
    public boolean drawnWhenFull() {
        return this != RANDOM;
    }
}
