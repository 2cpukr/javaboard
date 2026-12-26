package com.javaboard.domain.popup;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * An image put into a popup's body through the web editor ({@code popup_images}): a file of the popup image folder and
 * its size. It belongs to no popup ({@code popupId} null) until the popup is saved with it, and again once it is saved
 * without it.
 */
@Entity
@Table(name = "popup_images")
public class PopupImage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "popup_id")
    private Long popupId;

    @Column(name = "stored_name", nullable = false, length = 64, unique = true)
    private String storedName;

    @Column(name = "image_width", nullable = false)
    private Integer width;

    @Column(name = "image_height", nullable = false)
    private Integer height;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PopupImage() {
    }

    public PopupImage(String storedName, int width, int height) {
        this.storedName = storedName;
        this.width = width;
        this.height = height;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    /** The popup no longer shows it. */
    public void letGo() {
        popupId = null;
    }

    public Long getId() { return id; }
    public Long getPopupId() { return popupId; }
    public String getStoredName() { return storedName; }
    public int getWidth() { return width; }
    public int getHeight() { return height; }
    public Instant getCreatedAt() { return createdAt; }
}
