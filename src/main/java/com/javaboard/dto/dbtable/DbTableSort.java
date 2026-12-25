package com.javaboard.dto.dbtable;

import java.util.Arrays;
import java.util.Locale;

/** A column the DB table list can be sorted by; names go up first when picked, amounts down. */
public enum DbTableSort {
    NAME("테이블"),
    ROWS("행(추정)"),
    DATA("데이터"),
    INDEX("인덱스"),
    TOTAL("전체");

    private final String label;

    DbTableSort(String label) {
        this.label = label;
    }

    /** The column named in the address, {@link #TOTAL} for anything else. */
    public static DbTableSort of(String value) {
        return Arrays.stream(values()).filter(sort -> sort.key().equals(value)).findFirst().orElse(TOTAL);
    }

    /** As written in the address. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String label() {
        return label;
    }

    public boolean number() {
        return this != NAME;
    }

    /** Whether the list goes up, from the address's {@code dir}; the column's own first way for anything else. */
    public boolean ascending(String direction) {
        return "asc".equals(direction) || !"desc".equals(direction) && this == NAME;
    }
}
