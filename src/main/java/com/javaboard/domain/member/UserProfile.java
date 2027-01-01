package com.javaboard.domain.member;

import com.javaboard.domain.mail.MailBounce;
import com.javaboard.dto.common.NicknameLook;
import jakarta.persistence.*;
import org.hibernate.annotations.DynamicUpdate;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** A member's name, nickname and email. Saved with only the changed columns ({@link DynamicUpdate}), like {@link User}. */
@Entity
@DynamicUpdate
@Table(name = "user_profiles")
public class UserProfile {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @OneToOne(fetch = FetchType.LAZY)
    @MapsId
    @JoinColumn(name = "user_id")
    private User user;

    @Column(length = 80)
    private String name;

    @Column(nullable = false, unique = true, length = 80)
    private String nickname;

    /** What the nickname is compared by ({@link NicknameLook#key}), so look-alikes are taken too; follows the nickname. */
    @Column(name = "nickname_key", unique = true, length = NicknameLook.MAX_KEY_LENGTH)
    private String nicknameKey;

    @Column(name = "nickname_changed_at")
    private Instant nicknameChangedAt;

    @Column(unique = true, length = 120)
    private String email;

    @Column(name = "email_verified", nullable = false)
    private Boolean emailVerified = false;

    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    /** Why a mail to {@link #email} came back (V208), {@code null} for none: gone once the email changes, is verified or is tried again. */
    @Enumerated(EnumType.STRING)
    @Column(name = "email_bounce", length = 20)
    private MailBounce emailBounce;

    @Column(name = "email_bounced_at")
    private Instant emailBouncedAt;

    @Column(length = 30)
    private String phone;

    /** The member's profile text is public and not empty ({@code MemberBio}); written only by {@code MemberBioService}. */
    @Column(name = "bio_shown", nullable = false)
    private boolean bioShown = false;

    /** The member's signature is not empty ({@code MemberBio}); written only by {@code MemberBioService}. */
    @Column(name = "signature_shown", nullable = false)
    private boolean signatureShown = false;

    /** The member's nickname icon ({@code MemberIconStore} file name), {@code null} for none; only {@code MemberIconService}. */
    @Column(name = "icon_file", length = 40)
    private String iconFile;

    /** An administrator took nickname icons away from the member (V162); only {@code MemberIconService}. */
    @org.hibernate.annotations.ColumnDefault("false")
    @Column(name = "icon_banned", nullable = false)
    private boolean iconBanned = false;

    /** The member keeps their posts and comments away from AI apps (MCP connector, V63); only {@code McpHiddenMembers}. */
    @Column(name = "mcp_hidden", nullable = false)
    private boolean mcpHidden = false;

    /** "요약 있는 것만" over "오늘의 링크" (V210); read and changed by service/linksummary/TodayLinkChoice. */
    @Column(name = "links_told_only", nullable = false)
    private boolean linksToldOnly = false;

    /** The member sees only one AdSense unit on a page (V163); only {@code OneAdsense}. */
    @org.hibernate.annotations.ColumnDefault("false")
    @Column(name = "one_adsense", nullable = false)
    private boolean oneAdsense = false;

    /** What the member picked for 내 게시판 (V199), keys in order with commas (a board's id, or a shortcut's word), {@code null} for none; only {@code MyBoards}. */
    @Column(name = "my_boards")
    private String myBoards;

    /** How a wide screen shows them, {@code null} until the member chooses: {@link MyBoardsShape#TOP}. */
    @Enumerated(EnumType.STRING)
    @Column(name = "my_boards_shape")
    private MyBoardsShape myBoardsShape;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected UserProfile() {
    }

    public UserProfile(User user, String nickname) {
        this.user = user;
        this.userId = user.getId();
        setNickname(nickname);
    }

    @PrePersist
    protected void onCreate() {
        if (this.userId == null && this.user != null) {
            this.userId = this.user.getId();
        }
        Instant now = Instant.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = now;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getUserId() { return userId; }
    public User getUser() { return user; }
    public String getName() { return name; }
    public String getNickname() { return nickname; }
    public String getNicknameKey() { return nicknameKey; }
    public Instant getNicknameChangedAt() { return nicknameChangedAt; }
    public String getEmail() { return email; }
    public Boolean getEmailVerified() { return emailVerified; }
    public Instant getEmailVerifiedAt() { return emailVerifiedAt; }
    public MailBounce getEmailBounce() { return emailBounce; }
    public Instant getEmailBouncedAt() { return emailBouncedAt; }
    public String getPhone() { return phone; }
    public boolean isBioShown() { return bioShown; }
    public boolean isSignatureShown() { return signatureShown; }
    public String getIconFile() { return iconFile; }
    public boolean isIconBanned() { return iconBanned; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void setName(String name) { this.name = name; }
    public void setNickname(String nickname) {
        this.nickname = nickname;
        var key = NicknameLook.key(nickname);
        this.nicknameKey = key.isEmpty() ? null : key;
    }
    public void setNicknameChangedAt(Instant nicknameChangedAt) { this.nicknameChangedAt = nicknameChangedAt; }
    public void setEmail(String email) {
        if (!Objects.equals(email, this.email)) {
            forgetEmailBounce();
        }
        this.email = email;
    }
    public void setEmailVerified(Boolean emailVerified) {
        if (Boolean.TRUE.equals(emailVerified)) {
            forgetEmailBounce();
        }
        this.emailVerified = emailVerified;
    }

    /** A mail to the member's email came back. */
    public void emailBounced(MailBounce bounce, Instant at) {
        this.emailBounce = bounce;
        this.emailBouncedAt = at;
    }

    public void forgetEmailBounce() {
        this.emailBounce = null;
        this.emailBouncedAt = null;
    }

    public void setEmailVerifiedAt(Instant emailVerifiedAt) { this.emailVerifiedAt = emailVerifiedAt; }
    public void setPhone(String phone) { this.phone = phone; }

    /** The keys in {@link #myBoards}; none for {@code null}. */
    public static List<String> pickedKeys(String kept) {
        return kept == null || kept.isEmpty() ? List.of() : List.of(kept.split(","));
    }
}
