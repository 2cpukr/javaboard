package com.javaboard.domain.collection;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * A member's 내 글 모음 (V127): the page that shows the posts they chose ({@link PostCollectionItem}) at
 * {@code /moum/<publicKey>}, while they keep it open. One per member; closing it keeps everything. One without a
 * member is the site's ({@link SiteCollection}, V129).
 */
@Entity
@Table(name = "post_collections", uniqueConstraints = {
        @UniqueConstraint(name = "uk_post_collections_member", columnNames = "member_id"),
        @UniqueConstraint(name = "uk_post_collections_key", columnNames = "public_key")})
public class PostCollection {

    /** What changing the address now would be. */
    public enum AddressChange {
        /** No post was ever put in: as often as they like. */
        FREE,
        /** From the random address, with posts: does not count. */
        FIRST,
        LAST,
        NONE
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", updatable = false)
    private Long memberId;

    @Column(name = "public_key", nullable = false, length = 20)
    private String publicKey;

    /** A post was ever put in, also when none is there now. */
    @Column(name = "had_post", nullable = false)
    private Boolean hadPost = false;

    @Column(name = "address_chosen", nullable = false)
    private Boolean addressChosen = false;

    /** The one change allowed after a post was put in is used. */
    @Column(name = "address_changed", nullable = false)
    private Boolean addressChanged = false;

    @Column(name = "is_open", nullable = false)
    private Boolean open = false;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CollectionStyle style = CollectionStyle.TILES;

    @Column(length = 40)
    private String theme;

    @Column(name = "theme_colors", length = 60)
    private String themeColors;

    @Column(name = "footer_doc", columnDefinition = "TEXT")
    private String footerDoc;

    @Column(name = "footer_text", columnDefinition = "TEXT")
    private String footerText;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PostCollection() {
    }

    public PostCollection(Long memberId, String publicKey) {
        this.memberId = memberId;
        this.publicKey = publicKey;
    }

    /** The site's: its key is no member's address and is never shown. */
    public static PostCollection ofSite() {
        return new PostCollection(null, ".");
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

    public void postAdded() {
        this.hadPost = true;
    }

    public AddressChange addressChange() {
        if (!hadPost) {
            return AddressChange.FREE;
        }
        if (!addressChosen) {
            return AddressChange.FIRST;
        }
        return addressChanged ? AddressChange.NONE : AddressChange.LAST;
    }

    public void changeAddress(String address) {
        this.addressChanged = addressChange() == AddressChange.LAST;
        this.addressChosen = true;
        this.publicKey = address;
    }

    public void open(boolean open) {
        this.open = open;
    }

    public void changeStyle(CollectionStyle style) {
        this.style = style;
    }

    /** One of the site's themes; {@code null} follows the site's. */
    public void useTheme(String theme) {
        this.theme = theme;
        this.themeColors = null;
    }

    /** An imported theme's colours ({@code CollectionPalette.code}). */
    public void useColors(String colors) {
        this.theme = null;
        this.themeColors = colors;
    }

    /** The footer under each of its posts; {@code null} for none. */
    public void changeFooter(String doc, String text) {
        this.footerDoc = doc;
        this.footerText = text;
    }

    public Long getId() { return id; }
    /** {@code null} for the site's. */
    public Long getMemberId() { return memberId; }
    public boolean isOfSite() { return memberId == null; }
    /** Whether it is this member's ({@code null}: a visitor, nobody's). */
    public boolean isOf(Long viewerId) { return memberId != null && memberId.equals(viewerId); }
    public String getPublicKey() { return publicKey; }
    public boolean hadPost() { return hadPost; }
    public boolean isAddressChosen() { return addressChosen; }
    public boolean isOpen() { return Boolean.TRUE.equals(open); }
    public CollectionStyle getStyle() { return style; }
    public String getTheme() { return theme; }
    public String getThemeColors() { return themeColors; }
    public String getFooterDoc() { return footerDoc; }
    public String getFooterText() { return footerText; }
    public Instant getUpdatedAt() { return updatedAt; }
}
