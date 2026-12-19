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
 * Someone who gets emergency alerts on Telegram (V87 {@code telegram_recipients}): a name for administrators, the
 * Telegram chat id and the alert kinds they chose ({@code EmergencyAlertKind} ids, comma separated).
 */
@Entity
@Table(name = "telegram_recipients")
public class TelegramRecipient {

    public static final int MAX_NAME = 50;
    public static final int MAX_CHAT_ID = 32;
    public static final int MAX_KINDS = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", nullable = false, length = MAX_NAME)
    private String name;

    @Column(name = "chat_id", nullable = false, unique = true, length = MAX_CHAT_ID)
    private String chatId;

    @Column(name = "alert_kinds", nullable = false, length = MAX_KINDS)
    private String alertKinds;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected TelegramRecipient() {
    }

    public TelegramRecipient(String name, String chatId, Collection<String> kinds) {
        change(name, chatId, kinds);
    }

    public void change(String name, String chatId, Collection<String> kinds) {
        this.name = name;
        this.chatId = chatId;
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

    public String getName() {
        return name;
    }

    public String getChatId() {
        return chatId;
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
