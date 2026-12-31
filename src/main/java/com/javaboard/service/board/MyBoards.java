package com.javaboard.service.board;

import com.javaboard.domain.member.MyBoardsShape;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.dto.board.BoardMenu;
import com.javaboard.dto.board.MenuPick;
import com.javaboard.dto.member.MemberCardView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.service.board.home.QuickIcons;
import com.javaboard.service.board.home.SiteMenu;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 내 게시판: the boards a member picked with the star beside a board's name (user decision 2026-12-30), or with the switches of
 * 마이페이지, where everything in the menu and the icon shortcuts over it can be picked (2026-12-31, {@link MenuPick}); the
 * menu itself stays as it is. Shown as a group of their own: on a wide screen in the shape the member chose
 * ({@link MyBoardsShape}), on a phone alone in the row of names over the lists (BoardStrip); the same on every device and in
 * the app. Kept in the member's profile row ({@code user_profiles.my_boards}, keys in the order they were picked), which every
 * page reads anyway, so showing them asks nothing. What the member may no longer see, or is turned off, is left out when they
 * are shown. Templates: {@code @myBoards.among(siteMember, siteBoards)}.
 */
@Service("myBoards")
public class MyBoards {

    /** Their keys fit in the column, which is 255 letters long. */
    public static final int MAX = 20;

    private final UserProfileRepository profiles;
    private final QuickIcons icons;
    private final SiteMenu menu;

    public MyBoards(UserProfileRepository profiles, QuickIcons icons, SiteMenu menu) {
        this.profiles = profiles;
        this.icons = icons;
        this.menu = menu;
    }

    /** The switches of one group of the menu. */
    public record Group(String name, List<MenuPick> picks) {
    }

    /** Everything that can be picked, as the member sees it: the icon shortcuts, then the menu's own groups. */
    public List<Group> groups(List<BoardMenu> seen) {
        var groups = new ArrayList<Group>();
        groups.add(new Group("바로가기", icons.shown().stream()
                .map(icon -> new MenuPick(icon.key(), icon.name(), icon.path(), null, icon.icon(), icon.inApp())).toList()));
        var boards = seen == null ? List.<BoardMenu>of() : seen;
        var arranged = menu.groups(boards);
        if (arranged == null) {
            boards.forEach(group -> groups.add(new Group(group.groupName(), group.boards().stream().map(MenuPick::of).toList())));
        } else {
            var byCode = boards.stream().flatMap(group -> group.boards().stream())
                    .collect(Collectors.toMap(BoardMenu.Item::code, MenuPick::of, (one, same) -> one));
            arranged.forEach(group -> groups.add(new Group(group.name(), group.links().stream()
                    .map(link -> link.board() == null ? link(link) : byCode.get(link.board())).toList())));
        }
        groups.removeIf(group -> group.picks().isEmpty());
        return groups;
    }

    private static MenuPick link(SiteMenu.Link link) {
        return new MenuPick("link-" + Integer.toHexString(link.href().hashCode()), link.name(), link.href(), null, null, false);
    }

    /** What the signed-in member picked, of what they see now; empty for a visitor and on a page without the menu. */
    public List<MenuPick> among(MemberCardView member, List<BoardMenu> seen) {
        return member == null || seen == null ? List.of() : among(member.myBoards(), seen);
    }

    /** Whether the page being drawn is this one, or under it. */
    public boolean here(MenuPick pick) {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return false;
        }
        var request = attributes.getRequest();
        var path = request.getRequestURI().substring(request.getContextPath().length());
        return path.equals(pick.href()) || pick.href().length() > 1 && path.startsWith(pick.href() + "/");
    }

    /** What the member picked, of what they see now, for the app. */
    @Transactional(readOnly = true)
    public List<MenuPick> of(Long userId, List<BoardMenu> seen) {
        return among(UserProfile.pickedKeys(profiles.findMyBoards(userId).orElse(null)), seen);
    }

    /**
     * Puts it among the member's, last, or takes it out; nothing changes when it already is so. What they no longer see
     * gives way when there is no room.
     */
    @Transactional
    public void keep(Long userId, String key, boolean mine, List<BoardMenu> seen) {
        // Two presses at once wait for each other, or one would be lost.
        if (profiles.lockRow(userId).isEmpty()) {
            throw new BusinessException(HttpStatus.CONFLICT, "이 계정은 내 게시판을 쓸 수 없습니다.");
        }
        var keys = new ArrayList<>(UserProfile.pickedKeys(profiles.findMyBoards(userId).orElse(null)));
        if (keys.contains(key) == mine) {
            return;
        }
        if (!mine) {
            keys.remove(key);
        } else {
            if (keys.size() >= MAX) {
                keys.retainAll(byKey(seen).keySet());
            }
            if (keys.size() >= MAX) {
                throw new BusinessException(HttpStatus.CONFLICT, "내 게시판은 " + MAX + "개까지 넣을 수 있습니다.");
            }
            keys.add(key);
        }
        save(userId, keys);
    }

    /** The same for something of the menu, not found when the member does not see it there. */
    @Transactional
    public void turn(Long userId, String key, boolean on, List<BoardMenu> seen) {
        if (on && !byKey(seen).containsKey(key)) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "메뉴에 없습니다.");
        }
        keep(userId, key, on, seen);
    }

    /** Moves it one place up or down among those the member sees; nothing changes at either end. */
    @Transactional
    public void move(Long userId, String key, boolean up, List<BoardMenu> seen) {
        profiles.lockRow(userId);
        var order = new ArrayList<>(of(userId, seen).stream().map(MenuPick::key).toList());
        int at = order.indexOf(key);
        int to = up ? at - 1 : at + 1;
        if (at >= 0 && to >= 0 && to < order.size()) {
            Collections.swap(order, at, to);
            arrange(userId, order);
        }
    }

    /** Puts the member's in this order; one that is not named, since the member does not see it now, stays behind them. */
    @Transactional
    public void arrange(Long userId, List<String> order) {
        profiles.lockRow(userId);
        var kept = UserProfile.pickedKeys(profiles.findMyBoards(userId).orElse(null));
        var arranged = new LinkedHashSet<>(order);
        arranged.retainAll(kept);
        arranged.addAll(kept);
        save(userId, arranged);
    }

    private void save(Long userId, Collection<String> keys) {
        profiles.updateMyBoards(userId, keys.isEmpty() ? null : String.join(",", keys));
    }

    /** How a wide screen shows them. */
    @Transactional
    public void shape(Long userId, MyBoardsShape shape) {
        profiles.updateMyBoardsShape(userId, shape);
    }

    private List<MenuPick> among(List<String> keys, List<BoardMenu> seen) {
        if (keys == null || keys.isEmpty()) {
            return List.of();
        }
        var picks = byKey(seen);
        return keys.stream().map(picks::get).filter(Objects::nonNull).toList();
    }

    /** What can be picked, with the boards that the administrator left out of the menu, which have a star as well. */
    private Map<String, MenuPick> byKey(List<BoardMenu> seen) {
        var picks = new HashMap<String, MenuPick>();
        groups(seen).forEach(group -> group.picks().forEach(pick -> picks.put(pick.key(), pick)));
        seen.forEach(group -> group.boards().forEach(board -> picks.putIfAbsent(board.id().toString(), MenuPick.of(board))));
        return picks;
    }
}
