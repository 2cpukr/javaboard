package com.javaboard.service.mcp.tool;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleListView;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.service.board.SecretAccess;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.mcp.McpBoards;
import com.javaboard.service.mcp.McpCaller;
import com.javaboard.service.mcp.McpHiddenMembers;
import com.javaboard.service.mcp.McpToolException;
import com.javaboard.service.message.BlockedMembers;
import com.javaboard.service.post.PostLister;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * A page of a board's list as an AI app is given it: what the web's list shows (titles, not text), without the posts
 * of members who keep their writing away from AI apps, members the reader blocked not named ({@link BlockedMembers}).
 */
@Component
class McpPostRows {

    private final McpHiddenMembers hidden;
    private final BlockedMembers blockedMembers;
    private final BoardSkins skins;

    McpPostRows(McpHiddenMembers hidden, BlockedMembers blockedMembers, BoardSkins skins) {
        this.hidden = hidden;
        this.blockedMembers = blockedMembers;
        this.skins = skins;
    }

    /** Refuses a caller who may not see the board's list on the web. */
    static void requireList(McpBoards.Opened opened, McpCaller caller) {
        if (!opened.permissions().list()) {
            throw new McpToolException("이 게시판의 목록을 볼 권한이 없습니다.");
        }
        if (PostLister.signInFirst(opened.board(), caller.userId())) {
            throw new McpToolException("로그인한 회원만 자기 글 목록을 볼 수 있는 게시판입니다.");
        }
    }

    List<Map<String, Object>> of(McpCaller caller, Board board, ArticleListView list) {
        var blocked = blockedMembers.keysOf(caller.userId());
        boolean titleIsPost = !skins.of(board.getSkin()).postPages();
        var seen = new HashSet<Long>(); // a notice above the posts is also among them: told once
        return Stream.concat(list.notices().stream(), list.rows().stream())
                .filter(row -> seen.add(row.id()) && !hidden.hiddenKey(row.authorKey()))
                .map(row -> {
                    boolean covered = BlockedMembers.hides(blocked, row.authorKey());
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", row.id());
                    item.put("title", row.secret() && !row.mine() ? SecretAccess.HIDDEN_ARTICLE
                            : covered && titleIsPost ? BlockedMembers.POST : row.title());
                    item.put("author", covered ? BlockedMembers.NAME : row.author());
                    item.put("date", row.date());
                    item.put("comments", row.comments());
                    if (row.notice()) {
                        item.put("notice", true);
                    }
                    item.put("url", caller.link(PostLinks.post(board.getCode(), row.id())));
                    return item;
                }).toList();
    }
}
