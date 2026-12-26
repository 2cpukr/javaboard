package com.javaboard.service.board;

import com.javaboard.dto.board.AiWrittenFilter;
import com.javaboard.dto.board.BoardMenu;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.AiWrittenSearch;
import com.javaboard.repository.board.AiWrittenSearch.Found;
import com.javaboard.repository.board.AiWrittenSearch.Wanted;
import com.javaboard.service.board.comment.CommentService;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.member.MemberRecords;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * What AI apps wrote for members, for an administrator to look through and delete (the MCP menu). Only on the boards
 * they manage, where they may delete and read secret posts anyway. Deleting is the board manager's own delete, one
 * after the other, each in its own transaction and in the board log: one that cannot go stays without stopping the rest.
 */
@Service
public class AiWrittenPosts {

    /** Rows on a page, and the most deleted at once. */
    public static final int PAGE_SIZE = 100;
    private static final int SHOWN_TEXT = 200;
    private static final String GONE = "탈퇴한 회원";

    /** One post, or a comment ({@code text}) on it; the member masked, {@code named} when there is more to show. */
    public record Row(Long id, String board, String path, String title, String text, boolean secret, int comments,
                      String member, boolean named, Long app, String writtenAt) {
    }

    /** How many were deleted, and why the others were not (each reason once). */
    public record Deleted(int deleted, int kept, List<String> reasons) {
    }

    /** One step of deleting everything found: what became of it, and the id to go on {@code below}, null when done. */
    public record Step(Deleted result, Long below) {
    }

    private final AiWrittenSearch search;
    private final BoardAccess boards;
    private final ArticleService articles;
    private final CommentService comments;
    private final MemberRecords members;
    private final MemberDisplayNames names;
    private final DisplayTime displayTime;

    public AiWrittenPosts(AiWrittenSearch search, BoardAccess boards, ArticleService articles, CommentService comments,
                          MemberRecords members, MemberDisplayNames names, DisplayTime displayTime) {
        this.search = search;
        this.boards = boards;
        this.articles = articles;
        this.comments = comments;
        this.members = members;
        this.names = names;
        this.displayTime = displayTime;
    }

    /** The boards the administrator manages, in display order. */
    public List<BoardMenu.Item> boards(Authentication admin) {
        return List.copyOf(managed(admin).values());
    }

    /** One page (1-based), newest first; {@code apps}: the ids of the app chosen, or null for every app. */
    public Page<Row> page(Authentication admin, AiWrittenFilter filter, Collection<Long> apps, int page) {
        var managed = managed(admin);
        var found = find(filter.comments(), wanted(managed, filter, apps, null), PageRequest.of(PageNavigation.index(page), PAGE_SIZE));
        var people = names.of(found.stream().map(Found::authorId).filter(Objects::nonNull).toList());
        return found.map(one -> {
            var board = managed.get(one.boardId());
            var path = "/boards/" + board.code() + "/" + one.articleId();
            return new Row(one.id(), board.name(), filter.comments() ? path + "?c=" + one.id() : path, one.title(),
                    cut(one.text()), one.secret(), one.comments(),
                    one.authorId() == null ? GONE : MemberDisplayNames.maskedNameOf(people, one.authorId()),
                    one.authorId() != null && MemberDisplayNames.knownNameOf(people, one.authorId()) != null, one.app(),
                    displayTime.formatMinutes(one.writtenAt()));
        });
    }

    /** The id of the newest one the filter finds, or null: everything found now is what is not above it. */
    public Long newest(Authentication admin, AiWrittenFilter filter, Collection<Long> apps) {
        return find(filter.comments(), wanted(managed(admin), filter, apps, null), PageRequest.of(0, 1))
                .stream().findFirst().map(Found::id).orElse(null);
    }

    /** Whose post or comment {@code id} is, whole; empty when no AI app wrote it on a board the administrator manages. */
    public Optional<LogPersonal> personal(Authentication admin, boolean comment, long id) {
        return byIds(admin, comment, List.of(id)).stream().findFirst().filter(one -> one.authorId() != null)
                .map(one -> LogPersonal.named(one.authorId(), names.known(one.authorId()), null));
    }

    /** Deletes those of {@code ids} that an AI app wrote on the boards the administrator manages. */
    public Deleted delete(Authentication admin, Long adminMemberId, boolean comment, Collection<Long> ids) {
        return delete(admin, managed(admin), adminMemberId, comment, byIds(admin, comment, ids));
    }

    /**
     * Deletes everything the filter finds with an id under {@code below}, {@link #PAGE_SIZE} at a time, newest first: the
     * screen asks again with the id it got back until there is none. What came after the screen was shown stays, and so
     * does what cannot go, without being tried twice. A filter that narrows nothing is refused.
     */
    public Step deleteFound(Authentication admin, Long adminMemberId, AiWrittenFilter filter, Collection<Long> apps, long below) {
        if (!filter.narrowed()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "AI 앱, 게시판, 회원, 쓴 날 중 하나는 골라야 찾은 것을 모두 지울 수 있습니다.");
        }
        var managed = managed(admin);
        var found = find(filter.comments(), wanted(managed, filter, apps, below), PageRequest.of(0, PAGE_SIZE));
        var rows = found.getContent();
        return new Step(delete(admin, managed, adminMemberId, filter.comments(), rows),
                found.hasNext() ? rows.getLast().id() : null);
    }

    private Deleted delete(Authentication admin, Map<Long, BoardMenu.Item> managed, Long adminMemberId, boolean comment,
                           List<Found> rows) {
        var reasons = new LinkedHashMap<String, Integer>();
        int deleted = 0;
        for (var one : rows) {
            try {
                var board = boards.open(managed.get(one.boardId()).code());
                var permissions = boards.permissions(admin, board);
                if (comment) {
                    comments.delete(board, one.articleId(), one.id(), adminMemberId, permissions);
                } else {
                    articles.delete(board, one.id(), adminMemberId, permissions);
                }
                deleted++;
            } catch (BusinessException stays) {
                if (stays.getStatus() != HttpStatus.NOT_FOUND) { // gone meanwhile: what was asked for
                    reasons.merge(stays.getMessage(), 1, Integer::sum);
                }
            }
        }
        return new Deleted(deleted, reasons.values().stream().mapToInt(Integer::intValue).sum(), List.copyOf(reasons.keySet()));
    }

    private Wanted wanted(Map<Long, BoardMenu.Item> managed, AiWrittenFilter filter, Collection<Long> apps, Long below) {
        return new Wanted(filter.board() == null ? managed.keySet()
                : managed.containsKey(filter.board()) ? List.of(filter.board()) : List.of(), apps,
                filter.member().isEmpty() ? null : members.idsNamed(filter.member()),
                filter.from() == null ? null : displayTime.startOf(filter.from()),
                filter.to() == null ? null : displayTime.startOf(filter.to().plusDays(1)), null, below);
    }

    private List<Found> byIds(Authentication admin, boolean comment, Collection<Long> ids) {
        return find(comment, new Wanted(managed(admin).keySet(), null, null, null, null, ids, null),
                PageRequest.of(0, PAGE_SIZE)).getContent();
    }

    private Page<Found> find(boolean comment, Wanted wanted, PageRequest page) {
        return comment ? search.comments(wanted, page) : search.posts(wanted, page);
    }

    private Map<Long, BoardMenu.Item> managed(Authentication admin) {
        return boards.managed(admin).stream().flatMap(group -> group.boards().stream())
                .collect(Collectors.toMap(BoardMenu.Item::id, item -> item, (first, same) -> first, LinkedHashMap::new));
    }

    private static String cut(String text) {
        return text == null || text.length() <= SHOWN_TEXT ? text : text.substring(0, SHOWN_TEXT) + "…";
    }
}
