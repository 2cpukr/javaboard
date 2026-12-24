package com.javaboard.domain.member;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Something other than members that the latest {@link MemberLevelChange} changed (V131): a removed level, a board's rules, a mailing, a setting. */
@Entity
@Table(name = "member_level_change_items")
public class MemberLevelChangeItem {

    public static final int LABEL_LENGTH = 1000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "item_key", nullable = false, length = 200)
    private String itemKey;

    @Column(nullable = false, length = 100)
    private String menu;

    @Column(nullable = false, length = LABEL_LENGTH)
    private String label;

    @Column(name = "from_level", nullable = false)
    private int fromLevel;

    @Column(name = "to_level", nullable = false)
    private int toLevel;

    @Column(columnDefinition = "TEXT")
    private String state;

    protected MemberLevelChangeItem() {
    }

    public MemberLevelChangeItem(String itemKey, String menu, String label, int fromLevel, int toLevel, String state) {
        this.itemKey = itemKey;
        this.menu = menu;
        this.label = label.length() > LABEL_LENGTH ? label.substring(0, LABEL_LENGTH - 1) + "…" : label;
        this.fromLevel = fromLevel;
        this.toLevel = toLevel;
        this.state = state;
    }

    public Long getId() { return id; }
    public String getItemKey() { return itemKey; }
    public String getMenu() { return menu; }
    public String getLabel() { return label; }
    public int getFromLevel() { return fromLevel; }
    public int getToLevel() { return toLevel; }
    public String getState() { return state; }
}
