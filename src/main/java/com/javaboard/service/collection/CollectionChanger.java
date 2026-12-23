package com.javaboard.service.collection;

import com.javaboard.domain.collection.PostCollection;

import java.util.function.Consumer;

/**
 * Changes one collection for someone who may: a member's own ({@link CollectionEditor#of}) or a site collection for its
 * manager ({@code SiteCollectionDesk}). Whoever makes one checks that, holds the collection and writes the audit log.
 */
@FunctionalInterface
public interface CollectionChanger {

    /** Runs the change; {@code detail} says what for the audit log. */
    void change(String detail, Consumer<PostCollection> change);
}
