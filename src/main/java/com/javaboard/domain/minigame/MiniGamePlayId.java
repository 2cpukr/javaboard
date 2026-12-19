package com.javaboard.domain.minigame;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;

/** One member's rounds of one game on one day (storage time zone). */
@Embeddable
public class MiniGamePlayId implements Serializable {

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "play_date", nullable = false)
    private LocalDate playDate;

    @Column(name = "game", nullable = false, length = 30)
    private String game;

    protected MiniGamePlayId() {
    }

    public MiniGamePlayId(Long userId, LocalDate playDate, String game) {
        this.userId = userId;
        this.playDate = playDate;
        this.game = game;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof MiniGamePlayId id && Objects.equals(userId, id.userId)
                && Objects.equals(playDate, id.playDate) && Objects.equals(game, id.game);
    }

    @Override
    public int hashCode() {
        return Objects.hash(userId, playDate, game);
    }
}
