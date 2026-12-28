package com.javaboard.domain.minigame;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A round of 섯다 a member has cards for but has not answered yet ({@code sutda_rounds}, V170): one per member, deleted
 * once they go or fold. It holds the computer's cards too, which must not reach the browser before that.
 */
@Entity
@Table(name = "sutda_rounds")
public class SutdaRound {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "play_date", nullable = false)
    private LocalDate playDate;

    @Column(name = "round_no", nullable = false)
    private int roundNo;

    @Column(name = "bet", nullable = false)
    private long bet;

    /** The member's two cards, then the computer's, as card numbers ("4,14,0,3"). */
    @Column(name = "cards", nullable = false, length = 20)
    private String cards;

    protected SutdaRound() {
    }

    public SutdaRound(Long userId, LocalDate playDate, int roundNo, long bet, List<Integer> cards) {
        this.userId = userId;
        this.playDate = playDate;
        this.roundNo = roundNo;
        this.bet = bet;
        this.cards = cards.stream().map(String::valueOf).collect(Collectors.joining(","));
    }

    public Long getUserId() { return userId; }

    public LocalDate getPlayDate() { return playDate; }

    public int getRoundNo() { return roundNo; }

    public long getBet() { return bet; }

    /** Which of the member's rounds it is ("2026-12-28:3"): in its points' target, and in the page's 가기 and 죽기. */
    public String key() {
        return playDate + ":" + roundNo;
    }

    /** The four card numbers, the member's two first. */
    public List<Integer> cardNumbers() {
        return Stream.of(cards.split(",")).map(Integer::valueOf).toList();
    }
}
