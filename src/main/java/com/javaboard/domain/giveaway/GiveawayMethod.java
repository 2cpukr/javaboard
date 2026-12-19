package com.javaboard.domain.giveaway;

/** How a giveaway picks its winners. */
public enum GiveawayMethod {
    /** The first applicants win; it closes as soon as it is full. */
    FIRST_COME("선착순"),
    /** Winners are drawn at random from the applicants when it ends. */
    RANDOM("추첨");

    private final String label;

    GiveawayMethod(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
