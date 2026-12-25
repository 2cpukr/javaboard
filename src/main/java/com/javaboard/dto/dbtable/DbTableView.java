package com.javaboard.dto.dbtable;

import java.util.List;

/** One table: its size, its fields and its indexes. */
public record DbTableView(DbTableRow summary, List<Field> fields, List<Index> indexes) {

    /** A field; {@code defaultValue} is "자동 번호" for a number the database gives, empty without a default. */
    public record Field(String name, String type, boolean required, String defaultValue) {
    }

    /** An index with the fields it is on; {@code kind} is "기본 키", "중복 불가" or empty. */
    public record Index(String name, String fields, String kind, String size) {
    }
}
