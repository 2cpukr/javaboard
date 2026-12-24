package com.javaboard.domain.popup;

import jakarta.persistence.*;

import java.time.Instant;

/** What the statistics screen shows of a deleted popup, whose daily counts are kept ({@code deleted_popups}). */
@Entity
@Table(name = "deleted_popups")
public class DeletedPopup {

    /** The id the popup had. */
    @Id
    @Column(name = "popup_id")
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "popup_type", nullable = false, length = 20)
    private PopupType type;

    @Column(name = "deleted_at", nullable = false)
    private Instant deletedAt;

    protected DeletedPopup() {
    }

    public DeletedPopup(Popup popup, Instant deletedAt) {
        this.id = popup.getId();
        this.name = popup.getName();
        this.type = popup.getType();
        this.deletedAt = deletedAt;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public PopupType getType() { return type; }
    public Instant getDeletedAt() { return deletedAt; }
}
