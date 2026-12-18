package com.javaboard.dto.attendance;

import com.javaboard.dto.common.PlainText;
import com.javaboard.service.wordfilter.NoBannedWords;

/**
 * Today's attendance ({@code POST /attendance}): the greeting, or with rock-paper-scissors the phrase and the hand; the
 * length limits are settings, checked by {@code AttendanceRules} and {@code AttendanceRpsRules}.
 */
public class AttendanceForm {

    @PlainText(message = "덕담에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
    @NoBannedWords
    private String greeting;

    /** The rock-paper-scissors hand (ROCK, SCISSORS, PAPER) when the site uses that attendance. */
    private String hand;

    public String getGreeting() { return greeting; }

    public void setGreeting(String greeting) { this.greeting = greeting; }

    public String getHand() { return hand; }

    public void setHand(String hand) { this.hand = hand; }
}
