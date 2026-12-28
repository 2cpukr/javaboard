package com.javaboard.dto.minigame;

/** A bet on a round of 섯다 ({@code POST /games/sutda}; kept in the session for the next round's form); checked by {@code SutdaGame}. */
public class SutdaForm implements java.io.Serializable {

    private Long bet;

    public SutdaForm() {
    }

    public SutdaForm(Long bet) {
        this.bet = bet;
    }

    public Long getBet() { return bet; }

    public void setBet(Long bet) { this.bet = bet; }
}
