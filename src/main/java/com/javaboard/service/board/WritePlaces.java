package com.javaboard.service.board;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.BoardPermissions;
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

    /**
     * Where a visitor ({@code viewerId} is {@code null}) pressing 글쓰기 in the board's list comes back to once signed in:
     * its write page, or the list where a line is written; {@code null} (no such button) for who is signed in, where
     * visitors write without signing in, and on a board where not every member may write.
     */
    @Transactional(readOnly = true)
    public String afterSignIn(Board board, BoardPermissions permissions, Long viewerId) {
        if (viewerId != null) {
            return null;
        }
        var skin = skins.of(board.getSkin());
        var base = "/boards/" + board.getCode();
        var page = skin.writePath(base);
        if (permissions.write()) {
            return skin.writeForm() == null ? page : null;
        }
        return access.membersWrite(board) ? Optional.ofNullable(page).orElse(base) : null;
    }

    private Place place(BoardMenu.Item board) {
        var base = "/boards/" + board.code();
        return new Place(board.name(), directory.byId(board.id())
                .flatMap(entry -> Optional.ofNullable(skins.of(entry.skin()).writePath(base))).orElse(base));
    }
}
