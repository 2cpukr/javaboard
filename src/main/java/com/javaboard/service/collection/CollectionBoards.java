package com.javaboard.service.collection;

import com.javaboard.dto.board.BoardMenu;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.repository.board.BoardEntry;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.List;

/** The boards whose posts someone may put into a collection. */
@Component
public class CollectionBoards {

    private final BoardAccess access;
    private final BoardDirectory boards;
    private final CollectionPosts posts;

    public CollectionBoards(BoardAccess access, BoardDirectory boards, CollectionPosts posts) {
        this.access = access;
        this.boards = boards;
        this.posts = posts;
    }

    /** Those open, allowing it, readable to this viewer and to every member, and showing every member's posts. */
    public List<BoardMenu.Item> open(Authentication viewer) {
        return access.readable(viewer).stream().flatMap(group -> group.boards().stream())
                .filter(BoardMenu.Item::everyPost)
                .filter(board -> boards.byId(board.id()).filter(BoardEntry::collection)
                        .flatMap(entry -> boards.withSettings(entry.code())).filter(open -> posts.takes(open, false)).isPresent()).toList();
    }
}
