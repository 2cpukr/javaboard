package com.javaboard.domain.common;

/** Something listed in an {@link OrderedGroup} (or in none, {@code groupId} null) at a place administrators choose. */
public interface GroupedItem {

    /** The key administrators' requests name it by. */
    String itemKey();

    Long getGroupId();

    int getSortOrder();

    /** Puts the item in the group ({@code null} = none) at this place. */
    void placeIn(Long groupId, int sortOrder);

    /** Changes its place within its group. */
    void moveTo(int sortOrder);
}
