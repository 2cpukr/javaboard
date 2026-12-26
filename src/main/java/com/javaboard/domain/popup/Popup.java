package com.javaboard.domain.popup;

import com.javaboard.domain.board.ContentFormat;
import jakarta.persistence.*;

import java.time.Instant;

/**
 * A popup notice ({@code popups}): a window or layer with a plain-text or web-editor body, a size, an optional
 * position and background image, an optional link, shown while active and inside its period on the pages and to the
 * visitors it names. {@code hideDays} is the "N일 동안 보지 않기" it offers (0: none).
 */
@Entity
@Table(name = "popups")
public class Popup {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "popup_type", nullable = false, length = 10)
    private PopupType type = PopupType.LAYER;

    @Column(name = "starts_at")
    private Instant startsAt;

    @Column(name = "ends_at")
    private Instant endsAt;

    @Column(nullable = false)
    private Integer width = 400;

    @Column(nullable = false)
    private Integer height = 400;

    @Column(name = "position_top")
    private Integer positionTop;

    /** From the middle of the screen to the popup's own middle, to the left below 0. */
    @Column(name = "offset_x")
    private Integer offsetX;

    @Column(name = "background_image", length = 64)
    private String backgroundImage;

    @Column(name = "image_fill", nullable = false)
    private Boolean imageFill = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "content_format", nullable = false, length = 10)
    private ContentFormat contentFormat = ContentFormat.TEXT;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content = "";

    @Column(name = "content_doc", columnDefinition = "TEXT")
    private String contentDoc;

    @Column(name = "link_url", length = 500)
    private String linkUrl;

    @Column(name = "open_in_new_window", nullable = false)
    private Boolean openInNewWindow = false;

    @Column(name = "hide_days", nullable = false)
    private Integer hideDays = 1;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private PopupPlacement placement = PopupPlacement.HOME;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private PopupAudience audience = PopupAudience.ALL;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder = 0;

    @Column(name = "is_active", nullable = false)
    private Boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Popup() {
    }

    public Popup(String name) {
        this.name = name;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = updatedAt = Instant.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    /** Where, when, to whom and how it opens. */
    public void place(String name, PopupType type, PopupPlacement placement, PopupAudience audience, Instant startsAt,
                      Instant endsAt, boolean active) {
        this.name = name;
        this.type = type;
        this.placement = placement;
        this.audience = audience;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.active = active;
    }

    /** Switches it on or off; false when it was so already. */
    public boolean turn(boolean on) {
        boolean changed = isActive() != on;
        active = on;
        return changed;
    }

    /**
     * Its box: size, place (top, and across from the middle of the screen; null: centered), background image (null: none) and whether its image (the background, or
     * a body of nothing but an image) fills it instead of keeping its own size.
     */
    public void frame(int width, int height, Integer top, Integer offsetX, String backgroundImage, boolean imageFill) {
        this.width = width;
        this.height = height;
        this.positionTop = top;
        this.offsetX = offsetX;
        this.backgroundImage = backgroundImage;
        this.imageFill = imageFill;
    }

    /** Its body: plain text, or the checked editor document with its plain text. */
    public void write(ContentFormat format, String content, String contentDoc) {
        this.contentFormat = format;
        this.content = content;
        this.contentDoc = format == ContentFormat.RICH ? contentDoc : null;
    }

    /** Its link (null: none) and the "다시 보지 않기" days. */
    public void behave(String linkUrl, boolean openInNewWindow, int hideDays) {
        this.linkUrl = linkUrl;
        this.openInNewWindow = linkUrl != null && openInNewWindow;
        this.hideDays = hideDays;
    }

    /** Active and inside its period at {@code now}. */
    public boolean isShowingAt(Instant now) {
        return isActive() && (startsAt == null || !now.isBefore(startsAt)) && (endsAt == null || now.isBefore(endsAt));
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public PopupType getType() { return type; }
    public Instant getStartsAt() { return startsAt; }
    public Instant getEndsAt() { return endsAt; }
    public int getWidth() { return width; }
    public int getHeight() { return height; }
    public Integer getPositionTop() { return positionTop; }
    public Integer getOffsetX() { return offsetX; }
    public String getBackgroundImage() { return backgroundImage; }
    public boolean isImageFill() { return Boolean.TRUE.equals(imageFill); }
    public ContentFormat getContentFormat() { return contentFormat; }
    public String getContent() { return content; }
    public String getContentDoc() { return contentDoc; }
    public String getLinkUrl() { return linkUrl; }
    public boolean isOpenInNewWindow() { return Boolean.TRUE.equals(openInNewWindow); }
    public int getHideDays() { return hideDays; }
    public PopupPlacement getPlacement() { return placement; }
    public PopupAudience getAudience() { return audience; }
    public int getSortOrder() { return sortOrder; }

    /** Its place in the list, 0 first (shown on top). */
    public void moveTo(int sortOrder) {
        this.sortOrder = sortOrder;
    }
    public boolean isActive() { return Boolean.TRUE.equals(active); }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
