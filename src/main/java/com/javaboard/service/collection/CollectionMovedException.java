package com.javaboard.service.collection;

/** The address is one a shown collection had before; {@link #key()} is the one it has now. */
public class CollectionMovedException extends RuntimeException {

    private final String key;

    CollectionMovedException(String key) {
        super("The collection has another address now", null, false, false);
        this.key = key;
    }

    public String key() {
        return key;
    }
}
