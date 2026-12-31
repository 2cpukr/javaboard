package com.javaboard.dto.board;

/**
 * Something a member may gather in 내 게시판 ({@code MyBoards}): a board, an icon shortcut or a link of the menu.
 *
 * @param key   as kept with the member: a board's id, the shortcut's word, or {@code link-} and a number for a link
 * @param board the board's code, {@code null} for anything else
 * @param icon  a shortcut's picture as a fragment expression, {@code null} for anything else
 * @param inApp whether the app has it too
 */
public record MenuPick(String key, String name, String href, String board, String icon, boolean inApp) {

    public static MenuPick of(BoardMenu.Item board) {
        return new MenuPick(board.id().toString(), board.name(), "/boards/" + board.code(), board.code(), null, true);
    }
}
