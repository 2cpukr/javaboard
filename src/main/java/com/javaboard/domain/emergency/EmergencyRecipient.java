package com.javaboard.domain.emergency;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

/**
 * Someone who gets emergency alerts by mail (V219 {@code emergency_recipients}): the
 * address and the alert kinds they chose ({@code EmergencyAlertKind} ids, comma separated).
 */
@Entity
@Table(name = "emergency_recipients")
public class EmergencyRecipient {

    public static final int MAX_EMAIL = 120;
    public static final int MAX_KINDS = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "email", nullable = false, unique = true, length = MAX_EMAIL)
    private String email;

    @Column(name = "alert_kinds", nullable = false, length = MAX_KINDS)
    private String alertKinds;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected EmergencyRecipient() {
    }

    public EmergencyRecipient(String email, Collection<String> kinds) {
        change(email, kinds);
    }

    public void change(String email, Collection<String> kinds) {
        this.email = email;
        this.alertKinds = String.join(",", kinds);
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public List<String> kinds() {
        return alertKinds.isEmpty() ? List.of() : Arrays.asList(alertKinds.split(","));
    }

    public boolean receives(String kind) {
        return kinds().contains(kind);
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
