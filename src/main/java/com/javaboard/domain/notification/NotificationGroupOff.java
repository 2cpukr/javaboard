package com.javaboard.domain.notification;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

/** A {@link NotificationGroup} the member does not want to be told about ({@code notification_group_offs}); none means on. */
@Entity
@Table(name = "notification_group_offs",
        uniqueConstraints = @UniqueConstraint(name = "uk_notification_group_offs", columnNames = {"user_id", "notification_group"}))
public class NotificationGroupOff {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "notification_group", nullable = false, length = 20)
    private NotificationGroup group;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected NotificationGroupOff() {
    }

    public NotificationGroupOff(Long userId, NotificationGroup group) {
        this.userId = userId;
        this.group = group;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }
}
