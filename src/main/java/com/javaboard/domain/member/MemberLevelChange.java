package com.javaboard.domain.member;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * The latest change of many members' levels at once (V131), kept so it can be undone: at most one row. What it changed
 * is in {@link MemberLevelBefore} and {@link MemberLevelChangeItem}.
 */
@Entity
@Table(name = "member_level_changes")
public class MemberLevelChange {

    /** What was changed. */
    public enum Kind {
        /** Every member at {@code fromLevel} or above moved to {@code toLevel}. */
        BULK,
        /** The highest level lowered from {@code fromLevel} to {@code toLevel}. */
        HIGHEST
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Kind kind;

    @Column(name = "from_level", nullable = false)
    private int fromLevel;

    @Column(name = "to_level", nullable = false)
    private int toLevel;

    @Column(nullable = false)
    private int members;

    /** The administrator's user id; not a foreign key, since the row soon goes. */
    @Column(name = "changed_by")
    private Long changedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected MemberLevelChange() {
    }

    public MemberLevelChange(Kind kind, int fromLevel, int toLevel, Long changedBy) {
        this.kind = kind;
        this.fromLevel = fromLevel;
        this.toLevel = toLevel;
        this.changedBy = changedBy;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public Kind getKind() { return kind; }
    public int getFromLevel() { return fromLevel; }
    public int getToLevel() { return toLevel; }
    public int getMembers() { return members; }
    public Long getChangedBy() { return changedBy; }
    public Instant getCreatedAt() { return createdAt; }

    /** How many members it moved. */
    public void moved(int members) {
        this.members = members;
    }
}
