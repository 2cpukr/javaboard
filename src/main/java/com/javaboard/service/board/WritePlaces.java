package com.javaboard.service.board;

import com.javaboard.domain.security.AclPermission;
import com.javaboard.dto.board.BoardMenu;
import com.javaboard.service.board.skin.BoardSkins;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/** The boards a member may list and write on, by group in display order, with where one writes there. */
@Service
public class WritePlaces {

    private final BoardAccess access;
    private final BoardDirectory directory;
    private final BoardSkins skins;

    public WritePlaces(BoardAccess access, BoardDirectory directory, BoardSkins skins) {
        this.access = access;
        this.directory = directory;
        this.skins = skins;
    }

    public record Place(String name, String href) {
    }

    public record Group(String name, List<Place> places) {
    }

    /** A board without a page to write on (one line a post) is written on its list. */
    @Transactional(readOnly = true)
    public List<Group> of(Authentication authentication) {
        var writable = access.with(authentication, AclPermission.WRITE);
        return access.menu(authentication).stream()
                .map(group -> new Group(group.groupName(), group.boards().stream()
                        .filter(board -> writable.contains(board.id())).map(this::place).toList()))
                .filter(group -> !group.places().isEmpty()).toList();
    }

    private Place place(BoardMenu.Item board) {
        var base = "/boards/" + board.code();
        return new Place(board.name(), directory.byId(board.id())
                .flatMap(entry -> Optional.ofNullable(skins.of(entry.skin()).writePath(base))).orElse(base));
    }
}
