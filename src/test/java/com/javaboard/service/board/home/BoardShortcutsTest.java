package com.javaboard.service.board.home;

import com.javaboard.domain.board.ListScope;
import com.javaboard.dto.board.BoardMenu;
import com.javaboard.repository.board.BoardEntry;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.board.skin.BoardSkin;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.board.skin.OneLineBoardSkin;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The boards among the sidebar's icons: the first 한줄 board the viewer may see, whatever its code is. */
class BoardShortcutsTest {

    private final BoardDirectory directory = mock(BoardDirectory.class);
    private final BoardShortcuts shortcuts = new BoardShortcuts(directory,
            new BoardSkins(List.of(basic(), new OneLineBoardSkin())));

    /** A skin without an icon. */
    private static BoardSkin basic() {
        var skin = mock(BoardSkin.class);
        when(skin.id()).thenReturn("basic");
        return skin;
    }

    private static BoardEntry board(long id, String skin) {
        return new BoardEntry(id, "b" + id, "게시판" + id, ListScope.ALL, true, 1L, "그룹", false, false, false, skin,
                false, false);
    }

    /** The menu of a viewer who may see these boards. */
    private static List<BoardMenu> menu(long... ids) {
        return java.util.Arrays.stream(ids).mapToObj(id -> new BoardMenu(id, "그룹" + id,
                List.of(new BoardMenu.Item(id, "b" + id, "게시판" + id, true)))).toList();
    }

    @Test
    void theFirstOneLineBoardTheViewerMaySeeHasAnIcon() {
        when(directory.all()).thenReturn(List.of(board(1, "basic"), board(2, OneLineBoardSkin.ID), board(3, OneLineBoardSkin.ID)));
        var icon = new OneLineBoardSkin().shortcutIcon();
        assertThat(shortcuts.of(menu(1, 2, 3))).containsExactly(new BoardShortcuts.Shortcut("b2", "게시판2", icon));
        assertThat(shortcuts.of(menu(1, 3))).as("the first is hidden from this viewer")
                .containsExactly(new BoardShortcuts.Shortcut("b3", "게시판3", icon));
        assertThat(shortcuts.of(menu(1))).as("no 한줄 board to see").isEmpty();
        assertThat(shortcuts.of(null)).as("a page without the layout's model").isEmpty();
    }
}
