package com.javaboard.dto.common;

/** A choice of where a list search looks (an enum constant), with the name shown in {@code fragments/search-fold :: words}. */
public interface SearchField {

    String name();

    String label();
}
