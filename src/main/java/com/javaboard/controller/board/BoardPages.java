package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.BoardMenu;
import com.javaboard.security.DatabaseUserPrincipal;
import org.springframework.security.core.Authentication;

import java.util.List;

/** Small helpers shared by the controllers of pages that show posts. */
public final class BoardPages {

    private BoardPages() {
    }

    /** The readable boards of the board's group, shown as tabs above its pages. */
    static List<BoardMenu.Item> tabs(List<BoardMenu> menu, Board board) {
        return menu.stream().filter(group -> group.groupId().equals(board.getGroup().getId()))
                .findFirst().map(BoardMenu::boards).orElse(List.of());
    }

    /** Not signed in (who may be offered to sign in). */
    public static boolean isVisitor(Authentication authentication) {
        return authentication == null || !authentication.isAuthenticated()
                || "anonymousUser".equals(authentication.getPrincipal());
    }

    /** The address of a post. */
    public static String postPath(String code, Long articleId) {
        return "/boards/" + code + "/" + articleId;
    }

    /** Signed in with an administrator account (no member-only things; what they may do is in their permissions). */
    static boolean isAdministrator(DatabaseUserPrincipal principal) {
        return principal != null && principal.getAdminUserId() != null;
    }

    /**
     * The signed-in account's user id, administrators included (they write, comment and own their posts like
     * members), or {@code null} for visitors.
     */
    public static Long userId(DatabaseUserPrincipal principal) {
        return principal == null ? null : principal.getUserId();
    }

    /** The signed-in member's id, or {@code null} for visitors and administrators (for member-only things: scraps). */
    public static Long memberId(DatabaseUserPrincipal principal) {
        return principal == null || principal.getAdminUserId() != null ? null : principal.getUserId();
    }
}
