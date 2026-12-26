package com.javaboard.domain.board;

/**
 * The spare columns of a post (V44) a board skin may keep its own values in ({@link ArticleExtras}): five text
 * columns, two whole numbers (for sorting and ranges, e.g. a price) and a date (e.g. a closing date). A skin names
 * the column of each of its fields; people never see these names.
 */
public enum ExtraColumn {
    TEXT_1(Kind.TEXT, "text1"), TEXT_2(Kind.TEXT, "text2"), TEXT_3(Kind.TEXT, "text3"), TEXT_4(Kind.TEXT, "text4"),
    TEXT_5(Kind.TEXT, "text5"),
    NUMBER_1(Kind.NUMBER, "number1"), NUMBER_2(Kind.NUMBER, "number2"),
    DATE_1(Kind.DATE, "date1");

    /** What a column holds. */
    public enum Kind { TEXT, NUMBER, DATE }

    /** The longest text a text column holds. */
    public static final int MAX_TEXT_LENGTH = 255;

    private final Kind kind;
    private final String attribute;

    ExtraColumn(Kind kind, String attribute) {
        this.kind = kind;
        this.attribute = attribute;
    }

    public Kind kind() {
        return kind;
    }

    /** Its name in {@link ArticleExtras}, for queries. */
    public String attribute() {
        return attribute;
    }
}
