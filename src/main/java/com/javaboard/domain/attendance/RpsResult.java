package com.javaboard.domain.attendance;

/** A rock-paper-scissors round's result for the member ({@code attendance_checks.rps_result}). */
public enum RpsResult {
    WIN("승", "연승"),
    DRAW("무", "연무"),
    LOSE("패", "연패");

    private final String label;
    private final String streakLabel;

    RpsResult(String label, String streakLabel) {
        this.label = label;
        this.streakLabel = streakLabel;
    }

    public String label() { return label; }

    public String streakLabel() { return streakLabel; }
}
