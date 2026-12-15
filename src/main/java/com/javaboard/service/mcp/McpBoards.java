package com.javaboard.service.mcp;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.BoardMenu;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.BoardEntry;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.BoardDirectory;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * The boards an AI app may read for its caller: open boards administrators left open to AI apps (V63
 * {@code boards.mcp_open}) whose posts the caller may read on the web. Never more than the web: a visitor's AI app
 * reads what a visitor reads, a member's what that member reads. Board names and permissions come from the kept board
 * list and permission rules ({@link BoardDirectory}, the ACL cache), so finding the boards costs no query.
 */
@Component
public class McpBoards {

    /** A board the caller's AI app may read, with what the caller may do there. */
    public record Opened(Board board, BoardPermissions permissions) {
    }

    static final String CLOSED = "게시판을 찾을 수 없거나 AI에 열려 있지 않습니다.";

    private final BoardAccess access;
    private final BoardDirectory directory;

    public McpBoards(BoardAccess access, BoardDirectory directory) {
        this.access = access;
        this.directory = directory;
    }

    /** The boards the caller's AI app may read, by group in display order. */
    public List<BoardMenu> readable(Authentication authentication) {
        var groups = new ArrayList<BoardMenu>();
        for (var group : access.readable(authentication)) {
            var boards = group.boards().stream().filter(item -> open(item.id())).toList();
            if (!boards.isEmpty()) {
                groups.add(new BoardMenu(group.groupId(), group.groupName(), boards));
            }
        }
        return groups;
    }

    /** Whether administrators left the board open to AI apps. */
    public boolean open(long boardId) {
        return directory.byId(boardId).map(BoardEntry::mcpOpen).orElse(false);
    }

    /** Whether administrators left the board with this code open to AI apps. */
    public boolean openCode(String code) {
        return directory.byCode(code).map(BoardEntry::mcpOpen).orElse(false);
    }

    /** The board with this code when the caller's AI app may read it; a tool error otherwise. */
    public Opened open(String code, Authentication authentication) {
        var entry = directory.byCode(code).filter(found -> found.open() && found.mcpOpen())
                .orElseThrow(() -> new McpToolException(CLOSED));
        Board board;
        try {
            board = access.open(entry.code());
        } catch (BusinessException gone) {
            throw new McpToolException(CLOSED);
        }
        var permissions = access.permissions(authentication, board);
        if (!permissions.read()) {
            throw new McpToolException(CLOSED);
        }
        return new Opened(board, permissions);
    }
}
