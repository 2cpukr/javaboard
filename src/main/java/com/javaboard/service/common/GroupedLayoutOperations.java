package com.javaboard.service.common;

import com.javaboard.dto.common.GroupRequest;
import com.javaboard.dto.common.PlaceRequest;

/**
 * What an admin screen arranged in groups offers its API ({@code GroupedLayoutApi}): moving an item and making,
 * changing and deleting groups. Implementations audit and keep the transaction.
 */
public interface GroupedLayoutOperations {

    void place(String key, PlaceRequest request);

    Long createGroup(GroupRequest request);

    /** Renames the group ({@code name}) or moves it one place ({@code direction}) or to a place ({@code position}). */
    void updateGroup(Long id, GroupRequest request);

    void deleteGroup(Long id);
}
