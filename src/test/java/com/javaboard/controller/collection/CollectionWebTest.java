package com.javaboard.controller.collection;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;

import java.net.http.HttpClient;
import java.util.Map;

/** What the tests of 내 글 모음 share: boards that allow it, putting posts in and the collection's address. */
abstract class CollectionWebTest extends BoardWebTest {

    static final String MINE = "/my/collection";
    static final String LOOK = MINE + "/look";

    /** A board of the group whose posts may be put into collections. */
    Board collected(BoardGroup group, String code, String name) {
        var board = board(group, code, name, true);
        allowCollection(board, true);
        return board;
    }

    /** A board read from {@code level} up only, in a group of its own (rules of a group reach its boards). */
    Board collectedFrom(String level, String code, String name) {
        var board = boardRepository.save(new Board(groupRepository.save(new BoardGroup(code + "_g", name + " 그룹", 0, true)), code,
                new BoardSettings(name, null, 5, DeletedCommentDisplay.SHOW_TEXT, 0, true)));
        for (var permission : new AclPermission[]{AclPermission.LIST, AclPermission.READ}) {
            allow("BOARD", board.getId(), permission, AclSubjectType.LEVEL, level);
        }
        for (var permission : new AclPermission[]{AclPermission.WRITE, AclPermission.COMMENT}) {
            allow("BOARD", board.getId(), permission, AclSubjectType.LEVEL, "2");
        }
        allowCollection(board, true);
        return board;
    }

    void allowCollection(Board board, boolean allowed) {
        jdbcTemplate.update("UPDATE boards SET use_collection = ? WHERE id = ?", allowed, board.getId());
    }

    /** Changes the board so that its posts are read from this level on. */
    void readableFrom(Board board, String level) {
        jdbcTemplate.update("DELETE FROM acl_policies WHERE resource_type = 'BOARD' AND resource_key = ? AND action = 'READ'",
                String.valueOf(board.getId()));
        allow("BOARD", board.getId(), AclPermission.READ, AclSubjectType.LEVEL, level);
    }

    static String post(Board board, long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    /** Presses "모음넣기" on the post and gives the page it comes back to. */
    String put(HttpClient client, Board board, long id) throws Exception {
        var sent = submitForm(client, post(board, id), MINE + "/posts", Map.of("board", board.getCode(), "id", String.valueOf(id)));
        return page(client, location(sent).replaceFirst("#.*", ""));
    }

    void open(HttpClient client, boolean open) throws Exception {
        submitForm(client, MINE, MINE + "/open", Map.of("open", String.valueOf(open)));
    }

    /** The address of the member's collection. */
    String address(String username) {
        return "/moum/" + jdbcTemplate.queryForObject("SELECT c.public_key FROM post_collections c JOIN users u "
                + "ON u.id = c.member_id WHERE u.username = ?", String.class, username);
    }
}
