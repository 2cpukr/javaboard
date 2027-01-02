package com.javaboard.service.collection;

import com.javaboard.domain.board.ArticleSummary;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ListScope;
import com.javaboard.domain.collection.PostCollection;
import com.javaboard.domain.collection.PostCollectionItem;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.dto.collection.CollectionScope;
import com.javaboard.repository.collection.PostCollectionItemRepository;
import com.javaboard.service.acl.MemberAclService;
import com.javaboard.service.board.BoardAcl;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.board.PostTeasers;
import com.javaboard.service.member.level.MemberLevels;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The posts of a collection with their boards, in the member's order, and who can read each. Reads the posts' summaries
 * once per board. A post no longer there or, in a member's collection, no longer theirs is left out.
 */
@Component
public class CollectionPosts {

    /** A chosen post: its place ({@code null} for one only looked at, {@link #found}), its board and its summary. */
    public record Chosen(PostCollectionItem item, Board board, ArticleSummary post) {

        /** Whether its board is open and lets members show its posts in their collections now. */
        public boolean allowed() {
            return board.isActive() && board.getGroup().isActive() && board.allowsCollection();
        }
    }

    private final PostCollectionItemRepository items;
    private final BoardDirectory boards;
    private final PostTeasers posts;
    private final MemberAclService acl;
    private final MemberLevels levels;

    public CollectionPosts(PostCollectionItemRepository items, BoardDirectory boards, PostTeasers posts,
                           MemberAclService acl, MemberLevels levels) {
        this.items = items;
        this.boards = boards;
        this.posts = posts;
        this.acl = acl;
        this.levels = levels;
    }

    @Transactional(readOnly = true)
    public List<Chosen> of(PostCollection collection) {
        var chosen = items.findByCollectionIdOrderBySortOrderAscIdDesc(collection.getId());
        var byBoard = chosen.stream().collect(Collectors.groupingBy(PostCollectionItem::getBoardId,
                Collectors.mapping(PostCollectionItem::getArticleId, Collectors.toList())));
        Map<Long, Board> open = new HashMap<>();
        Map<Long, ArticleSummary> found = new HashMap<>();
        byBoard.forEach((boardId, ids) -> boards.byId(boardId).flatMap(entry -> boards.withSettings(entry.code()))
                .ifPresent(board -> {
                    open.put(boardId, board);
                    found.putAll(posts.heads(boardId, ids).stream()
                            .collect(Collectors.toMap(ArticleSummary::getId, Function.identity())));
                }));
        return chosen.stream().filter(item -> found.containsKey(item.getArticleId()))
                .map(item -> new Chosen(item, open.get(item.getBoardId()), found.get(item.getArticleId())))
                .filter(post -> collection.isOfSite() || post.post().isWrittenBy(collection.getMemberId())).toList();
    }

    /** Posts found to choose from, with their boards; one of a board no longer there is left out. */
    @Transactional(readOnly = true)
    public List<Chosen> found(List<ArticleSummary> summaries) {
        var ofPosts = new HashMap<Long, Board>();
        summaries.stream().map(post -> post.getBoard().getId()).distinct().forEach(id ->
                boards.byId(id).flatMap(entry -> boards.withSettings(entry.code())).ifPresent(board -> ofPosts.put(id, board)));
        return summaries.stream().filter(post -> ofPosts.containsKey(post.getBoard().getId()))
                .map(post -> new Chosen(null, ofPosts.get(post.getBoard().getId()), post)).toList();
    }

    /** The picture of each that has one, by post id. */
    public Map<Long, String> pictures(List<Chosen> chosen) {
        var pictures = new HashMap<Long, String>();
        chosen.stream().collect(Collectors.groupingBy(Chosen::board)).forEach((board, onBoard) ->
                pictures.putAll(posts.pictures(board, onBoard.stream().map(post -> post.post().getId()).toList())));
        return pictures;
    }

    /** Who can read each of these posts now, by post id; each board's rules are looked at once. */
    public Map<Long, CollectionScope> scopes(List<Chosen> chosen) {
        var ofBoards = new HashMap<Board, CollectionScope>();
        var scopes = new HashMap<Long, CollectionScope>();
        for (var post : chosen) {
            scopes.put(post.post().getId(), post.post().isSecret() ? scope(post.board(), true)
                    : ofBoards.computeIfAbsent(post.board(), board -> scope(board, false)));
        }
        return scopes;
    }

    /** Whether a post of this board may be in a collection: the board allows it, and every member can read it. */
    public boolean takes(Board board, boolean secret) {
        return board.allowsCollection() && scope(board, secret).everyMember();
    }

    /** Why a post of this board may not be in a collection; {@code null} when it may. */
    public String refusal(Board board, boolean secret) {
        if (secret) {
            return "비밀글은 모음에 넣을 수 없습니다.";
        }
        return takes(board, false) ? null : board.allowsCollection()
                ? "모든 회원이 읽을 수 있는 게시판의 글만 모음에 넣을 수 있습니다." : "이 게시판의 글은 모음에 넣을 수 없습니다.";
    }

    /** Who can read a post of this board now. */
    public CollectionScope scope(Board board, boolean secret) {
        if (secret || board.getListScope() == ListScope.OWN) {
            return CollectionScope.of(CollectionScope.Kind.NOBODY);
        }
        var lowest = acl.lowestLevel(BoardAcl.BOARD, String.valueOf(board.getId()), AclPermission.READ, levels.highest());
        if (lowest.isEmpty()) {
            return CollectionScope.of(CollectionScope.Kind.CHOSEN);
        }
        return switch (lowest.getAsInt()) {
            case MemberLevels.VISITOR -> CollectionScope.of(CollectionScope.Kind.EVERYONE);
            case MemberLevels.NEW_MEMBER -> CollectionScope.of(CollectionScope.Kind.MEMBERS);
            default -> new CollectionScope(CollectionScope.Kind.LEVEL, lowest.getAsInt());
        };
    }
}
