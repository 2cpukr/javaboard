package com.javaboard.service.board.home;

import com.javaboard.dto.board.BoardMenu;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.board.skin.BoardSkins;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

/**
 * The boards among the sidebar's icon shortcuts (fragments/quick-icons): those whose skin has an icon for it
 * ({@code BoardSkin.shortcutIcon}, 한줄 게시판). One board for each icon, the first in the menu's order, since the icons
 * stand without their names and two alike could not be told apart. The menu bar (site.menu) does not change them.
 */
@Component
public class BoardShortcuts {

    private final BoardDirectory directory;
    private final BoardSkins skins;

    public BoardShortcuts(BoardDirectory directory, BoardSkins skins) {
        this.directory = directory;
        this.skins = skins;
    }

    /** One shortcut: the board's code and name, and its icon as a fragment expression. */
    public record Shortcut(String code, String name, String icon) {
    }

    /**
     * The shortcuts for a viewer who may see the lists of {@code boards}; none on a page drawn without the layout's
     * model (an error page), which passes null. Needs no query: the directory is kept in memory.
     */
    public List<Shortcut> of(List<BoardMenu> boards) {
        if (boards == null) {
            return List.of();
        }
        var icons = new HashMap<Long, String>();
        for (var board : directory.all()) {
            var icon = skins.of(board.skin()).shortcutIcon();
            if (icon != null) {
                icons.put(board.id(), icon);
            }
        }
        var shown = new HashSet<String>();
        return boards.stream().flatMap(group -> group.boards().stream())
                .filter(board -> icons.containsKey(board.id()) && shown.add(icons.get(board.id())))
                .map(board -> new Shortcut(board.code(), board.name(), icons.get(board.id()))).toList();
    }
}
