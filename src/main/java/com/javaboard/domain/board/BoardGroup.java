package com.javaboard.domain.board;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * A group of boards ({@code board_groups}), e.g. "커뮤니티". The code (used in addresses) is fixed once created. Who
 * may use its boards is set in {@code acl_policies} as resource {@code BOARD_GROUP} + id; boards without rules of
 * their own follow it.
 */
@Entity
@Table(name = "board_groups")
public class BoardGroup {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 30)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder = 0;

    @Column(name = "is_active", nullable = false)
    private Boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected BoardGroup() {
    }

    public BoardGroup(String code, String name, int sortOrder, boolean active) {
        this.code = code;
        this.sortOrder = sortOrder;
        change(name, active);
    }

    @PrePersist
    protected void onCreate() {
        createdAt = updatedAt = Instant.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public void change(String name, boolean active) {
        this.name = name;
        this.active = active;
    }

    /** Its place among the groups (written by the ▲▼ on the 게시판 그룹 screen). */
    public void place(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public int getSortOrder() { return sortOrder; }
    public boolean isActive() { return Boolean.TRUE.equals(active); }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
