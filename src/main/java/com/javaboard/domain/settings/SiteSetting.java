package com.javaboard.domain.settings;

import com.javaboard.domain.common.GroupedItem;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "site_settings")
public class SiteSetting implements GroupedItem {

    @Id
    @Column(name = "setting_key", length = 100)
    private String settingKey;

    @Column(name = "setting_value", nullable = false, columnDefinition = "TEXT")
    private String settingValue;

    @Column(name = "value_type", nullable = false, length = 20)
    private String valueType = "STRING";

    @Column(length = 255)
    private String description;

    /** The settings screen group (V27), {@code null} for 미분류. */
    @Column(name = "group_id")
    private Long groupId;

    /** The order within the group. */
    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder = 0;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected SiteSetting() {
    }

    public SiteSetting(String settingKey, String settingValue, String valueType, String description) {
        this.settingKey = settingKey;
        this.settingValue = settingValue;
        this.valueType = valueType != null ? valueType : "STRING";
        this.description = description;
    }

    @PrePersist
    protected void onCreate() {
        if (this.updatedAt == null) {
            this.updatedAt = Instant.now();
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public String getSettingKey() { return settingKey; }

    @Override
    public String itemKey() { return settingKey; }

    public String getSettingValue() { return settingValue; }
    public String getValueType() { return valueType; }
    public String getDescription() { return description; }
    public Instant getUpdatedAt() { return updatedAt; }
    @Override
    public Long getGroupId() { return groupId; }
    @Override
    public int getSortOrder() { return sortOrder; }

    public void setSettingValue(String settingValue) { this.settingValue = settingValue; }
    public void setValueType(String valueType) { this.valueType = valueType; }

    /** Puts the setting in a group ({@code null} = 미분류) at the given place. */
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
