package com.javaboard.service.board.home;

/** The box of the links members posted ({@code links} of {@link HomeLayout}), kept by the link summary module. */
public interface HomeLinks {

    /** Whether there is such a box at all (the links are summarised); without it its place on the home page is left out. */
    boolean kept();
}
