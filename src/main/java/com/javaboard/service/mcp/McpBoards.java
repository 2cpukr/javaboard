package com.javaboard.service.mcp;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.BoardMenu;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.BoardEntry;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.board.BoardDirectory;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The boards an AI app may use for its caller: open boards administrators left open to AI apps (V63
 * {@code boards.mcp_open}), by the board's own permissions as on the web (user decision 2026-12-27): LIST shows the
 * board and its post titles, READ the posts themselves. A visitor's AI app sees what a visitor sees, a member's what
 * that member sees. Board names and permissions come from the kept board list and permission rules
 * ({@link BoardDirectory}, the ACL cache), so finding the boards costs no query.
 */
@Component
public class McpBoards {

    /** A board the caller's AI app may list or read, with what the caller may do there. */
    public record Opened(Board board, BoardPermissions permissions) {
    }

    static final String CLOSED = "게시판을 찾을 수 없거나 AI에 열려 있지 않습니다.";
    static final String NOT_WRITABLE = "이 게시판은 AI 앱의 글쓰기를 받지 않습니다.";

    private final BoardAccess access;
    private final BoardSkins skins;
    private final BoardDirectory directory;

    public McpBoards(BoardAccess access, BoardDirectory directory, BoardSkins skins) {
        this.skins = skins;
        this.access = access;
        this.directory = directory;
    }

    /** The boards whose list the caller's AI app may see (LIST), by group in display order. */
    public List<BoardMenu> listed(Authentication authentication) {
        return openToAi(access.menu(authentication));
    }

    /** The boards whose posts the caller's AI app may read (READ), by id. */
    public Set<Long> readable(Authentication authentication) {
        return openToAi(access.readable(authentication)).stream().flatMap(group -> group.boards().stream())
                .map(BoardMenu.Item::id).collect(Collectors.toSet());
    }

    private List<BoardMenu> openToAi(List<BoardMenu> menu) {
        var groups = new ArrayList<BoardMenu>();
        for (var group : menu) {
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

    /** The board with this code when the caller's AI app may write there: administrators opened it for that, too. */
    public Opened writable(String code, McpCaller caller) {
        var opened = open(code, caller.authentication());
        if (!caller.write() || directory.byCode(code).filter(BoardEntry::mcpWritable).isEmpty()) {
            throw new McpToolException(NOT_WRITABLE);
        }
        return opened;
    }

    /** The boards where the caller's AI app may do {@code permission} (WRITE, COMMENT), by id; none for a reader. */
    public Set<Long> writable(McpCaller caller, AclPermission permission) {
        if (!caller.write() || directory.all().stream().noneMatch(BoardEntry::mcpWritable)) {
            return Set.of();
        }
        var allowed = access.with(caller.authentication(), permission);
        return directory.all().stream()
                .filter(board -> board.mcpWritable() && allowed.contains(board.id()))
                .filter(board -> permission != AclPermission.WRITE || skins.of(board.skin()).usesPostForm())
                .map(BoardEntry::id).collect(Collectors.toSet());
    }

    /**
     * The board with this code when the caller's AI app may see its list or read its posts; a tool error otherwise.
     * Which of the two a tool needs is up to the tool.
     */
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
        if (!permissions.list() && !permissions.read()) {
            throw new McpToolException(CLOSED);
        }
        return new Opened(board, permissions);
    }
}
