package com.javaboard.service.board.home;

/** The banners placed among the home page's boxes ({@code banner:} lines of {@link HomeLayout}), kept by the banner module. */
public interface ColumnBanners {

    /** Whether the banner group's place takes room on this page (it has a banner to draw now). */
    boolean takesRoomInColumn(String group);

    /** Whether there is a banner group with this code that shows in the home columns. */
    boolean isColumnGroup(String group);
}
