package com.javaboard.dto.minigame;

/** A bet on the snail race ({@code POST /games/snail}; kept in the session for the page after the race): the snail's number and the points; checked by {@code SnailGame}. */
public class SnailForm implements java.io.Serializable {

    private Integer snail;
    private Long bet;

    public Integer getSnail() { return snail; }

    public void setSnail(Integer snail) { this.snail = snail; }

    public Long getBet() { return bet; }

    public void setBet(Long bet) { this.bet = bet; }
}
