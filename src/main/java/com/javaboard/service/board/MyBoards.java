package com.javaboard.service.board;

import com.javaboard.domain.member.MyBoardsShape;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.dto.board.BoardMenu;
import com.javaboard.dto.member.MemberCardView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.UserProfileRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 내 게시판: the boards a member picked with the star beside a board's name (user decision 2026-12-30), shown as a
 * group of their own: on a wide screen in the shape the member chose ({@link MyBoardsShape}), on a phone alone in the row of
 * names over the lists (BoardStrip); the same boards on every device and in the app. Kept in the member's profile row
 * ({@code user_profiles.my_boards}, ids in the order they were picked), which every page reads anyway, so showing them asks
 * nothing. A board the member may no longer see is left out when they are shown. Templates:
 * {@code @myBoards.among(siteMember, siteBoards)}.
 */
@Service("myBoards")
public class MyBoards {

    /** As in the app, which gathers the posts of these boards. */
    public static final int MAX = 10;

    private final UserProfileRepository profiles;

    public MyBoards(UserProfileRepository profiles) {
        this.profiles = profiles;
    }

    /** The signed-in member's among the boards they may see now; empty for a visitor and on a page without the menu. */
    public List<BoardMenu.Item> among(MemberCardView member, List<BoardMenu> seen) {
        return member == null || seen == null ? List.of() : among(member.myBoards(), seen);
    }

    /** The member's among the boards they may see now, for the app. */
    @Transactional(readOnly = true)
    public List<BoardMenu.Item> of(Long userId, List<BoardMenu> seen) {
        return among(UserProfile.boardIds(profiles.findMyBoards(userId).orElse(null)), seen);
    }

    /**
     * Puts the board among the member's, last, or takes it out; nothing changes when it already is so. Boards they may no
     * longer see give way when there is no room.
     */
    @Transactional
    public void keep(Long userId, Long boardId, boolean mine, List<BoardMenu> seen) {
        // Two presses at once wait for each other, or one would be lost.
        if (profiles.lockRow(userId).isEmpty()) {
            throw new BusinessException(HttpStatus.CONFLICT, "이 계정은 내 게시판을 쓸 수 없습니다.");
        }
        var ids = new ArrayList<>(UserProfile.boardIds(profiles.findMyBoards(userId).orElse(null)));
        if (ids.contains(boardId) == mine) {
            return;
        }
        if (!mine) {
            ids.remove(boardId);
        } else {
            if (ids.size() >= MAX) {
                ids.retainAll(byId(seen).keySet());
            }
            if (ids.size() >= MAX) {
                throw new BusinessException(HttpStatus.CONFLICT, "내 게시판은 " + MAX + "개까지 넣을 수 있습니다.");
            }
            ids.add(boardId);
        }
        save(userId, ids);
    }

    /** Moves the board one place up or down among those the member sees; nothing changes at either end. */
    @Transactional
    public void move(Long userId, Long boardId, boolean up, List<BoardMenu> seen) {
        profiles.lockRow(userId);
        var order = new ArrayList<>(of(userId, seen).stream().map(BoardMenu.Item::id).toList());
        int at = order.indexOf(boardId);
        int to = up ? at - 1 : at + 1;
        if (at >= 0 && to >= 0 && to < order.size()) {
            Collections.swap(order, at, to);
            arrange(userId, order);
        }
    }

    /** Puts the member's boards in this order; one that is not named, since the member does not see it now, stays behind them. */
    @Transactional
    public void arrange(Long userId, List<Long> order) {
        profiles.lockRow(userId);
        var kept = UserProfile.boardIds(profiles.findMyBoards(userId).orElse(null));
        var arranged = new LinkedHashSet<>(order);
        arranged.retainAll(kept);
        arranged.addAll(kept);
        save(userId, arranged);
    }

    private void save(Long userId, Collection<Long> ids) {
        profiles.updateMyBoards(userId, ids.isEmpty() ? null : ids.stream().map(String::valueOf).collect(Collectors.joining(",")));
    }

    /** How a wide screen shows them. */
    @Transactional
    public void shape(Long userId, MyBoardsShape shape) {
        profiles.updateMyBoardsShape(userId, shape);
    }

    private static List<BoardMenu.Item> among(List<Long> ids, List<BoardMenu> seen) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        var boards = byId(seen);
        return ids.stream().map(boards::get).filter(Objects::nonNull).toList();
    }

    private static LinkedHashMap<Long, BoardMenu.Item> byId(List<BoardMenu> seen) {
        var boards = new LinkedHashMap<Long, BoardMenu.Item>();
        seen.forEach(group -> group.boards().forEach(board -> boards.put(board.id(), board)));
        return boards;
    }
}
