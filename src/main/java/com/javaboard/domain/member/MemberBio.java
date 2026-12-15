package com.javaboard.domain.member;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * A member's own profile text (마이페이지 > 프로필): plain text, shown under their posts and in the "프로필 보기" popup
 * while {@code public} and not empty. Kept out of {@link UserProfile} so reading a member never reads this text.
 */
@Entity
@Table(name = "member_bios")
public class MemberBio {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "is_public", nullable = false)
    private boolean open;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MemberBio() {
    }

    public MemberBio(Long userId) {
        this.userId = userId;
        this.content = "";
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    /** Public and not empty: shown to others. */
    public boolean shown() {
        return open && !content.isBlank();
    }

    public void change(String content, boolean open) {
        this.content = content == null ? "" : content;
        this.open = open;
    }

    public Long getUserId() { return userId; }
    public String getContent() { return content; }
    public boolean isOpen() { return open; }
}
