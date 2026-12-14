package com.javaboard.service.point.policy;

/** Points as the policy page writes them: "+10점", "-5점", with thousands separators. */
public final class PointText {

    private PointText() {
    }

    public static String signed(int points) {
        return (points > 0 ? "+" : "") + String.format("%,d", points) + "점";
    }

    public static String plain(int points) {
        return String.format("%,d", points) + "점";
    }
}
