package com.javaboard.service.collection.site;

import com.javaboard.domain.board.ArticleSummary;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.collection.SiteCollectionTakedown;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.dto.collection.SiteCollectionTakedownRow;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.board.PostTeasers;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** The posts of 글 내리기 요청 as the manager's list names them: read once per board. */
@Component
class TakedownPosts {

    private final BoardDirectory boards;
    private final PostTeasers posts;
    private final MemberDisplayNames names;
    private final DisplayTime displayTime;

    TakedownPosts(BoardDirectory boards, PostTeasers posts, MemberDisplayNames names, DisplayTime displayTime) {
        this.boards = boards;
        this.posts = posts;
        this.names = names;
        this.displayTime = displayTime;
    }

    /** {@code addable}: whether an allowed post (id) may be put in again; asked once for each. */
    List<SiteCollectionTakedownRow> rows(List<SiteCollectionTakedown> requests, Predicate<Long> addable) {
        var found = new HashMap<Long, ArticleSummary>();
        var boardOf = new HashMap<Long, Board>();
        var pictures = new HashMap<Long, String>();
        requests.stream().collect(Collectors.groupingBy(SiteCollectionTakedown::getBoardId,
                Collectors.mapping(SiteCollectionTakedown::getArticleId, Collectors.toSet()))).forEach((boardId, ids) ->
                boards.byId(boardId).flatMap(entry -> boards.withSettings(entry.code())).ifPresent(board -> {
                    boardOf.put(boardId, board);
                    posts.heads(boardId, ids).forEach(post -> found.put(post.getId(), post));
                    pictures.putAll(posts.pictures(board, ids));
                }));
        var authors = names.authors(found.values().stream().map(ArticleSummary::getAuthorId).filter(Objects::nonNull).toList());
        // Only a post's newest request offers to put it in again.
        var asked = new HashSet<Long>();
        return requests.stream().filter(request -> found.containsKey(request.getArticleId())).map(request -> {
            var post = found.get(request.getArticleId());
            var board = boardOf.get(request.getBoardId());
            boolean newest = asked.add(post.getId());
            return new SiteCollectionTakedownRow(post.getId(), board.getId(), board.getCode(), PostLinks.post(board.getCode(), post.getId()),
                    post.isSecret() ? SiteCollectionTakedowns.SECRET : post.getTitle(), board.getName(),
                    MemberDisplayNames.Author.of(authors, post.getAuthorId()).name(),
                    post.isSecret() ? null : pictures.get(post.getId()), displayTime.format(request.getRequestedAt()),
                    !request.isSeen(), request.isAllowed(), newest && request.isAllowed() && addable.test(post.getId()));
        }).toList();
    }
}
