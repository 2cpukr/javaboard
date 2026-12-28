package com.javaboard.dto.minigame.vote;

import com.javaboard.dto.common.PlainText;
import com.javaboard.service.wordfilter.NoBannedWords;

/** A candidate typed by a member, "A vs B" ({@code POST /games/vote/candidates}); lengths and links are {@code DailyVoteText}'s. */
public class DailyVoteForm {

    private static final String ONE_LINE = "줄바꿈이나 제어 문자는 넣을 수 없습니다.";

    @PlainText(message = ONE_LINE)
    @NoBannedWords
    private String choiceA;

    @PlainText(message = ONE_LINE)
    @NoBannedWords
    private String choiceB;

    public String getChoiceA() { return choiceA; }

    public void setChoiceA(String choiceA) { this.choiceA = choiceA; }

    public String getChoiceB() { return choiceB; }

    public void setChoiceB(String choiceB) { this.choiceB = choiceB; }
}
