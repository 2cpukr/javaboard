package com.javaboard.domain.menu;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** A sidebar group an administrator keeps open on every page (V169 {@code admin_menu_pins}). */
@Entity
@Table(name = "admin_menu_pins",
        uniqueConstraints = @UniqueConstraint(name = "uk_admin_menu_pins", columnNames = {"admin_user_id", "group_id"}))
public class AdminMenuPin {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "admin_user_id", nullable = false)
    private Long adminUserId;

    @Column(name = "group_id", nullable = false)
    private Long groupId;

    protected AdminMenuPin() {
    }

    public AdminMenuPin(Long adminUserId, Long groupId) {
        this.adminUserId = adminUserId;
        this.groupId = groupId;
    }
}
