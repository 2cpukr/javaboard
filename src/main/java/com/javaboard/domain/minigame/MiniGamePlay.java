package com.javaboard.domain.minigame;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * How many rounds a member played of a game on a day ({@code minigame_plays}, V78), for the daily limit. Only the count:
 * the points of each round are in the point history. Past days are deleted every night.
 */
@Entity
@Table(name = "minigame_plays")
public class MiniGamePlay {

    @EmbeddedId
    private MiniGamePlayId id;

    @Column(name = "plays", nullable = false)
    private int plays;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MiniGamePlay() {
    }

    public MiniGamePlay(MiniGamePlayId id) {
        this.id = id;
    }

    @PrePersist
    @PreUpdate
    protected void touch() {
        updatedAt = Instant.now();
    }

    /** Counts one more round; returns its number (1 = the day's first). */
    public int play() {
        return ++plays;
    }

    public MiniGamePlayId getId() { return id; }

    public int getPlays() { return plays; }
}
