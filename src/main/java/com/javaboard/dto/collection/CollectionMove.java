package com.javaboard.dto.collection;

/**
 * Where a post of a collection is moved to.
 *
 * @param before for {@link To#BEFORE}: the post it goes in front of, {@code null} for the end
 */
public record CollectionMove(To to, Long before) {

    public enum To { TOP, UP, DOWN, BEFORE }
}
