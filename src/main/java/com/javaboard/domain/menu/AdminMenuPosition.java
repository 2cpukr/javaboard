package com.javaboard.domain.menu;

import com.javaboard.domain.common.GroupedItem;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Where an admin menu sits in the sidebar (V28 {@code admin_menu_positions}): its group ({@code null} = above every
 * group), its order and whether it is hidden from the sidebar (V147; hiding takes no permission away). The menu itself is declared by its controllers ({@code @AdminMenu}).
 */
@Entity
@Table(name = "admin_menu_positions")
public class AdminMenuPosition implements GroupedItem {

    @Id
    @Column(name = "menu_key", length = 50)
    private String menuKey;

    @Column(name = "group_id")
    private Long groupId;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder = 0;

    @Column(name = "hidden", nullable = false)
    private boolean hidden;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AdminMenuPosition() {
    }

    public AdminMenuPosition(String menuKey) {
        this.menuKey = menuKey;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = updatedAt = Instant.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public String getMenuKey() { return menuKey; }

    @Override
    public String itemKey() { return menuKey; }

    public boolean isHidden() { return hidden; }

    /** Hides the menu from the sidebar or shows it again; returns whether that changed anything. */
    public boolean hide(boolean hidden) {
        boolean changed = this.hidden != hidden;
        this.hidden = hidden;
        return changed;
    }

    @Override
    public Long getGroupId() { return groupId; }

    @Override
    public int getSortOrder() { return sortOrder; }

    @Override
    public void placeIn(Long groupId, int sortOrder) {
        this.groupId = groupId;
        this.sortOrder = sortOrder;
    }

    @Override
    public void moveTo(int sortOrder) {
        this.sortOrder = sortOrder;
    }
}
