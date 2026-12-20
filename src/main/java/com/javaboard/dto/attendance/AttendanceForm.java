package com.javaboard.dto.attendance;

import com.javaboard.dto.common.PlainText;
import com.javaboard.service.wordfilter.NoBannedWords;

/**
 * Today's attendance ({@code POST /attendance}): the text (a greeting or a phrase, kept as the greeting) and the game's
 * choice (e.g. a rock-paper-scissors hand); the site's {@code AttendanceGame} checks both.
 */
public class AttendanceForm {

    @PlainText(message = "덕담에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
    @NoBannedWords
    private String greeting;

    /** The game's choice, e.g. the rock-paper-scissors hand (ROCK, SCISSORS, PAPER); the game checks it. */
    private String choice;

    public String getGreeting() { return greeting; }

    public void setGreeting(String greeting) { this.greeting = greeting; }

    public String getChoice() { return choice; }

    public void setChoice(String choice) { this.choice = choice; }
}
