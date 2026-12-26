package com.javaboard.service.board;

import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.ArticleSummary;
import com.javaboard.dto.board.PostState;
import com.javaboard.dto.member.MyBoardActivity;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.repository.board.BoardEntry;
import com.javaboard.service.board.skin.BoardSkin;
import com.javaboard.service.board.skin.BoardSkins;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The states of a member's own posts (내 글) on boards whose skin has them ({@link BoardSkin#states()}, e.g. 중고장터): how
 * many are in each, the ones in one of them, and each row's mark. Boards without states cost no query.
 */
@Component
class MyPostStates {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt", "id");

    private final BoardDirectory directory;
    private final BoardSkins skins;
    private final ArticleSummaryRepository summaries;

    MyPostStates(BoardDirectory directory, BoardSkins skins, ArticleSummaryRepository summaries) {
        this.directory = directory;
        this.skins = skins;
        this.summaries = summaries;
    }

    /** The board's states with the member's posts in each; empty for no board or one without states. */
    List<MyBoardActivity.StateTab> tabs(Long memberId, Long boardId) {
        return skin(boardId).map(BoardSkin::states).orElse(List.of()).stream()
                .map(state -> new MyBoardActivity.StateTab(state.key(), state.label(),
                        summaries.count(in(state, memberId, boardId)))).toList();
    }

    /** A page of the member's posts on the board in this state, newest first. */
    List<ArticleSummary> find(String key, Long memberId, Long boardId, Pageable page) {
        var state = skin(boardId).flatMap(skin -> skin.state(key)).orElseThrow();
        var newest = PageRequest.of(page.getPageNumber(), page.getPageSize(), NEWEST_FIRST);
        return summaries.findBy(in(state, memberId, boardId), query -> query.slice(newest)).getContent();
    }

    /** The rows of these posts with their states, and with 다시 올리기 on the author's own that may be put up again. */
    List<MyBoardActivity.Row> marked(List<MyBoardActivity.Row> rows, List<? extends ArticleHead> posts, boolean own) {
        var relistable = new HashSet<Long>();
        if (own) {
            posts.stream().collect(Collectors.groupingBy(post -> post.getBoard().getId())).forEach((boardId, onBoard) ->
                    skin(boardId).filter(skin -> !skin.states().isEmpty()).ifPresent(skin ->
                            relistable.addAll(skin.relistable(onBoard.getFirst().getBoard(), onBoard))));
        }
        var byId = posts.stream().collect(Collectors.toMap(ArticleHead::getId, post -> post));
        return rows.stream().map(row -> {
            var post = byId.get(row.articleId());
            return skin(post.getBoard().getId()).filter(skin -> !post.isNotice()).map(skin -> skin.stateBadge(post))
                    .map(badge -> row.marked(badge, relistable.contains(row.articleId()))).orElse(row);
        }).toList();
    }

    private Optional<BoardSkin> skin(Long boardId) {
        return boardId == null ? Optional.empty() : directory.byId(boardId).map(BoardEntry::skin).map(skins::of);
    }

    private static Specification<ArticleSummary> in(PostState state, Long memberId, Long boardId) {
        Specification<ArticleSummary> mine = (root, query, cb) -> cb.and(cb.equal(root.get("author").get("id"), memberId),
                cb.equal(root.get("board").get("id"), boardId));
        return mine.and(state.where());
    }
}
