package com.javaboard.dto.board;

/** A post's state in words, as its author's list of posts (내 글) shows it before the title ({@code BoardSkin.stateBadge}). */
public record PostStateBadge(String text, Tone tone) {

    /** How it is drawn: still open (green), paused (amber) or over (grey). */
    public enum Tone { OPEN, PAUSED, OVER }
}
