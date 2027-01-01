package com.javaboard.service.board;

import com.javaboard.domain.board.Board;

import java.util.List;

/**
 * Posts a site or module shows above a board's own on the first page of its list (e.g. paid for by their authors), a
 * bean. They stand below the notices marked "광고", on the web and in the app, and stay in their own place in the list
 * too; searches and lists of pictures only leave them out, the check buttons ("일반판매", "판매중만") do not.
 * Asked each time a first page is read, so it answers from memory. Visitors see the answer for as long as their copy of
 * the list is kept ({@link VisitorCache}).
 */
public interface TopPosts {

    /** The ids of the posts to show on this board now, in order; secret ones, notices and those not on the board are left out. */
    List<Long> of(Board board);
}
