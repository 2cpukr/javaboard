package com.javaboard.controller.site;

import com.javaboard.controller.linksummary.TodayLinkBoxes;
import com.javaboard.dto.board.BoardMenu;
import com.javaboard.dto.board.MenuPick;
import com.javaboard.dto.member.MemberCardView;
import com.javaboard.dto.linksummary.TodayLinksView;
import com.javaboard.service.board.MyBoards;
import com.javaboard.service.board.home.HomeLayout;
import com.javaboard.service.board.home.HomePopularPosts;
import com.javaboard.service.board.home.SiteMenu;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The row of board names over the lists of a phone and an upright tablet (fragments/phone-top, user decision
 * 2026-12-28): 최근, 링크, 인기 and the boards the visitor may list, in the order of the menu ({@link SiteMenu}). A member who
 * picked 내 게시판 ({@link MyBoards}) sees only those, and the board they are in, whose name stands nowhere else there; every
 * board is under 게시판 in the bar (user decision 2026-12-30). It stands on
 * the pages it leads to (the home page, {@code /recent}, {@code /popular} and a board's list), by their address; 인기 only
 * while there is a popular post to see, and 링크 (오늘의 링크, user decision 2027-01-01) while there is a new link. Templates: {@code @boardStrip.places(siteBoards, siteMember)}.
 */
@Component("boardStrip")
public class BoardStrip {

    private static final Pattern LIST = Pattern.compile("/boards/[A-Za-z0-9_-]+");

    private final SiteMenu menu;
    private final HomeLayout home;
    private final HomePopularPosts popular;
    private final MyBoards mine;
    private final TodayLinkBoxes links;

    public BoardStrip(SiteMenu menu, HomeLayout home, HomePopularPosts popular, MyBoards mine, TodayLinkBoxes links) {
        this.links = links;
        this.mine = mine;
        this.menu = menu;
        this.home = home;
        this.popular = popular;
    }

    /** One name of the row; {@code here} for the page being drawn. */
    public record Place(String name, String href, boolean here) {
    }

    /** The row for the page being drawn; empty where it does not stand, and on a site without a board to list. */
    public List<Place> places(List<BoardMenu> boards, MemberCardView member) {
        if (boards == null || boards.isEmpty() || !(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return List.of();
        }
        var request = attributes.getRequest();
        return places(boards, mine.among(member, boards), request.getRequestURI().substring(request.getContextPath().length()));
    }

    private List<Place> places(List<BoardMenu> boards, List<MenuPick> own, String path) {
        boolean recentHere = path.isEmpty() || path.equals("/") || path.equals("/recent");
        boolean popularHere = path.equals("/popular");
        boolean linksHere = TodayLinkBoxes.onPage(path);
        if (boards.isEmpty() || !recentHere && !popularHere && !linksHere && !LIST.matcher(path).matches()) {
            return List.of();
        }
        var places = new ArrayList<Place>();
        // A home page arranged without the newest posts has them on their own page only.
        var placed = home.placement();
        places.add(new Place("최근", placed != null && placed.recent() == 0 ? "/recent" : "/", recentHere));
        if (linksHere || links.leadsToPage()) {
            places.add(new Place("링크", TodayLinksView.PATH, linksHere));
        }
        var ids = boards.stream().flatMap(group -> group.boards().stream()).map(BoardMenu.Item::id).collect(Collectors.toSet());
        if (popularHere || !popular.on(ids, 1).isEmpty()) {
            places.add(new Place("인기", "/popular", popularHere));
        }
        var names = own.isEmpty() ? names(boards) : Stream.concat(own.stream().map(pick -> new SiteMenu.Link(pick.name(), pick.href(), pick.board())), names(boards)
                .filter(board -> path.equals(board.href()) && own.stream().noneMatch(mine -> board.board().equals(mine.board()))));
        names.forEach(board -> places.add(new Place(board.name(), board.href(), path.equals(board.href()))));
        return places;
    }

    private Stream<SiteMenu.Link> names(List<BoardMenu> boards) {
        var arranged = menu.groups(boards);
        return arranged != null ? arranged.stream().flatMap(group -> group.links().stream()).filter(link -> link.board() != null)
                : boards.stream().flatMap(group -> group.boards().stream())
                        .map(BoardStrip::link);
    }

    private static SiteMenu.Link link(BoardMenu.Item board) {
        return new SiteMenu.Link(board.name(), "/boards/" + board.code(), board.code());
    }
}
