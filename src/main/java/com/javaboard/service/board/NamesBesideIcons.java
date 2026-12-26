package com.javaboard.service.board;

import com.javaboard.service.board.skin.BoardSkins;
import org.springframework.stereotype.Component;

/**
 * Whether a board's pages show the nickname beside a nickname icon instead of the icon alone
 * ({@code BoardSkin.namesBesideIcons}, fragments/member: {@code @namesBesideIcons}). Read from the boards kept in memory,
 * so asking for every name on a page costs no query.
 */
@Component("namesBesideIcons")
public class NamesBesideIcons {

    private final BoardDirectory boards;
    private final BoardSkins skins;

    public NamesBesideIcons(BoardDirectory boards, BoardSkins skins) {
        this.boards = boards;
        this.skins = skins;
    }

    /** False for no board ({@code null}) or an unknown one. */
    public boolean on(String boardCode) {
        return boardCode != null && boards.byCode(boardCode).map(board -> skins.of(board.skin()).namesBesideIcons()).orElse(false);
    }
}
