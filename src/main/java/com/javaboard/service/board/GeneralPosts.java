package com.javaboard.service.board;

import com.javaboard.domain.board.ArticleSummary;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.SellerGroup;
import com.javaboard.repository.board.AiHeld;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.repository.board.BoardListChoiceRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.skin.BoardSkins;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * "일반판매" outside the board's own list: a member who left it on over a 중고장터 list ({@link ListChoices}) sees that
 * board's posts without its sellers' on the home page and in 최근 게시글 too (user decision 2026-12-31). Notices stay.
 */
@Component
public class GeneralPosts {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt", "id");

    private final BoardListChoiceRepository choices;
    private final BoardDirectory directory;
    private final BoardSkins skins;
    private final BoardRepository boards;
    private final ArticleSummaryRepository summaries;

    GeneralPosts(BoardListChoiceRepository choices, BoardDirectory directory, BoardSkins skins, BoardRepository boards,
                 ArticleSummaryRepository summaries) {
        this.choices = choices;
        this.directory = directory;
        this.skins = skins;
        this.boards = boards;
        this.summaries = summaries;
    }

    /** Of these boards, those the viewer narrowed; nothing is asked for a visitor or without a board that has sellers. */
    public Set<Long> narrowed(Authentication viewer, Collection<Long> boardIds) {
        if (viewer == null || !(viewer.getPrincipal() instanceof DatabaseUserPrincipal member)) {
            return Set.of();
        }
        var selling = boardIds.stream()
                .filter(id -> directory.byId(id).filter(board -> skins.of(board.skin()).hasSellers()).isPresent()).toList();
        return selling.isEmpty() ? Set.of() : Set.copyOf(choices.findGeneral(member.getUserId(), selling));
    }

    /** Whether the board has sellers whose posts can be left out. */
    public boolean hasSellers(Board board) {
        return skins.of(board.getSkin()).sellerGroup(board) != null;
    }

    /** The board's newest posts without its sellers'. */
    public List<ArticleSummary> newest(Board board, int count) {
        return page(List.of(board.getId()), sellers(List.of(board)), PageRequest.of(0, count));
    }

    /** A page of the posts of these boards together, newest first, those of the narrowed ones without their sellers'. */
    List<ArticleSummary> page(Collection<Long> boardIds, Set<Long> narrowed, Pageable page) {
        return page(boardIds, sellers(boards.findAllById(narrowed)), page);
    }

    /** How many posts the narrowed boards have together without their sellers'. */
    long count(Set<Long> narrowed) {
        return summaries.count(on(narrowed, sellers(boards.findAllById(narrowed))));
    }

    private List<ArticleSummary> page(Collection<Long> boardIds, Map<Long, SellerGroup> sellers, Pageable page) {
        Specification<ArticleSummary> withBoards = (root, query, cb) -> {
            root.fetch("board");
            return null;
        };
        // A slice: the posts are not counted.
        return summaries.findBy(withBoards.and(on(boardIds, sellers)), found -> found.slice(
                PageRequest.of(page.getPageNumber(), page.getPageSize(), NEWEST_FIRST))).getContent();
    }

    /** A board whose administrator chose no group any more has no sellers: all its posts stay. */
    private Map<Long, SellerGroup> sellers(Collection<Board> narrowed) {
        var groups = new HashMap<Long, SellerGroup>();
        for (var board : narrowed) {
            var group = skins.of(board.getSkin()).sellerGroup(board);
            if (group != null) {
                groups.put(board.getId(), group);
            }
        }
        return groups;
    }

    private static Specification<ArticleSummary> on(Collection<Long> boardIds, Map<Long, SellerGroup> sellers) {
        Specification<ArticleSummary> found = (root, query, cb) -> root.get("board").get("id").in(boardIds);
        found = found.and(AiHeld.leftOut());
        for (var seller : sellers.entrySet()) {
            Specification<ArticleSummary> elsewhere = (root, query, cb) ->
                    cb.notEqual(root.get("board").get("id"), seller.getKey());
            found = found.and(elsewhere.or(seller.getValue().othersAndNotices()));
        }
        return found;
    }
}
