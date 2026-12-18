package com.javaboard.domain.attendance;

/** A rock-paper-scissors hand ({@code attendance_checks.rps_hand}, {@code rps_server}). */
public enum RpsHand {
    ROCK("바위", "✊"),
    SCISSORS("가위", "✌️"),
    PAPER("보", "✋");

    private final String label;
    private final String symbol;

    RpsHand(String label, String symbol) {
        this.label = label;
        this.symbol = symbol;
    }

    public String label() { return label; }

    public String symbol() { return symbol; }

    /** This hand's result against {@code other}. */
    public RpsResult against(RpsHand other) {
        if (this == other) {
            return RpsResult.DRAW;
        }
        return other == beats() ? RpsResult.WIN : RpsResult.LOSE;
    }

    private RpsHand beats() {
        return switch (this) {
            case ROCK -> SCISSORS;
            case SCISSORS -> PAPER;
            case PAPER -> ROCK;
        };
    }
}
