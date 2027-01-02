package com.javaboard.domain.member;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * A member's own profile text and signature (마이페이지 > 프로필, 서명): plain text, the profile also as the web editor's document.
 * The profile is shown only in the
 * "프로필 보기" popup of their name while {@code public} and not empty; the signature under each of their posts while
 * not empty (V73). Kept out of {@link UserProfile} so reading a member never reads these texts.
 */
@Entity
@Table(name = "member_bios")
public class MemberBio {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    /** The web editor's document when it was written there (V226); {@code content} is then the text it holds. */
    @Column(name = "content_doc", columnDefinition = "TEXT")
    private String contentDoc;

    @Column(name = "is_public", nullable = false)
    private boolean open;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String signature = "";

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

    /** Not empty: shown under the member's posts. */
    public boolean signatureShown() {
        return !signature.isBlank();
    }

    public void changeSignature(String signature) {
        this.signature = signature == null ? "" : signature;
    }

    /** {@code contentDoc}: {@code null} for plain text. */
    public void change(String content, String contentDoc, boolean open) {
        this.content = content == null ? "" : content;
        this.contentDoc = contentDoc;
        this.open = open;
    }

    public Long getUserId() { return userId; }
    public String getContent() { return content; }
    public String getContentDoc() { return contentDoc; }
    public boolean isOpen() { return open; }
    public String getSignature() { return signature; }
}
