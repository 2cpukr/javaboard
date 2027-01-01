package com.javaboard.service.board;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ListScope;
import com.javaboard.dto.common.SearchWords;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.repository.common.TextMatch;
import com.javaboard.service.board.skin.BoardSkins;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * Who opens a post's content: everyone unless it is secret ({@link SecretAccess}), its board shows members only their
 * own posts ({@link ListScope#OWN}) or its skin closed it ({@code BoardSkin.closedNotice}, e.g. a job past its
 * deadline); then its author, administrators, the board's managers and whoever the skin also shows it to
 * ({@code BoardSkin.showsSecretTo}, e.g. those who commented). A post its author made secret on a board that shares such
 * posts (게시판 설정 "비밀글을 볼 수 있는 사람") also stays open to who commented on it.
 */
@Component
public class SecretReaders {

    static final String CONFIRMED_AD = "관리자가 광고로 확인한 글입니다. 글쓴이와 관리자만 볼 수 있습니다.";
    static final String OWN_ONLY = "글쓴이와 관리자만 볼 수 있는 글입니다.";

    private final BoardSkins skins;
    private final ArticleSummaryRepository summaries;
    private final ArticleCommentRepository comments;
    private final ReportedAds ads;

    public SecretReaders(BoardSkins skins, ArticleSummaryRepository summaries, ArticleCommentRepository comments,
                         ReportedAds ads) {
        this.ads = ads;
        this.comments = comments;
        this.skins = skins;
        this.summaries = summaries;
    }

    public boolean sees(Board board, ArticleHead article, Long viewerId, boolean moderator) {
        return refusal(board, article, viewerId, moderator) == null;
    }

    /** Refuses (403) a post the viewer may not open; a closed one with its notice ({@link ClosedPostException}), one that
     * is over with that ({@link EndedPostException}). */
    public void require(Board board, ArticleHead article, Long viewerId, boolean moderator) {
        var refusal = refusal(board, article, viewerId, moderator);
        if (refusal != null) {
            throw refusal;
        }
    }

    /** Whether the post is secret as an advertisement an administrator or board manager confirmed ({@link ReportedAds}). */
    boolean confirmedAd(ArticleHead article) {
        return !confirmedAds(List.of(article)).isEmpty();
    }

    /** Of these posts, those that are so (ids); nothing is asked when none is secret. */
    Set<Long> confirmedAds(List<? extends ArticleHead> posts) {
        var secret = posts.stream().filter(ArticleHead::isSecret).map(ArticleHead::getId).toList();
        return secret.isEmpty() ? Set.of() : ads.confirmed(secret);
    }

    /**
     * The posts a search may find for this viewer: a post closed to others ({@code BoardSkin.closedNotice}) only by its
     * title, which they still see, so its text cannot be guessed word by word.
     */
    public Specification<Article> searchable(SearchWords words, Long viewerId, boolean moderator) {
        Specification<Article> all = (root, query, cb) -> cb.conjunction();
        if (moderator) {
            return all;
        }
        var byTitle = TextMatch.<Article>everyWord(words, List.of(TextMatch.attribute("title")));
        for (var skin : skins.all()) {
            var open = skin.openPosts();
            if (open.isPresent()) {
                all = all.and(notOn(skin.id()).or(open.get()).or(byTitle).or(writtenBy(viewerId)));
            }
        }
        return all;
    }

    private static Specification<Article> notOn(String skin) {
        return (root, query, cb) -> {
            var ids = query.subquery(Long.class);
            var board = ids.from(Board.class);
            ids.select(board.get("id")).where(cb.equal(board.get("skin"), skin));
            return cb.not(root.get("board").get("id").in(ids));
        };
    }

    private static Specification<Article> writtenBy(Long viewerId) {
        return (root, query, cb) -> viewerId == null ? cb.disjunction() : cb.equal(root.get("author").get("id"), viewerId);
    }

    private BusinessException refusal(Board board, ArticleHead article, Long viewerId, boolean moderator) {
        if (moderator || viewerId != null && article.isWrittenBy(viewerId)) {
            return null;
        }
        if (!article.isSecret() && othersOnly(board, article, viewerId)) {
            return new BusinessException(HttpStatus.FORBIDDEN, OWN_ONLY);
        }
        var skin = skins.of(board.getSkin());
        var notice = article.isSecret() ? null : skin.closedNotice(article);
        if (!article.isSecret() && notice == null || viewerId != null && (skin.showsSecretTo(article, viewerId) || commented(board, article, viewerId))) {
            return null;
        }
        if (notice != null) {
            return new ClosedPostException(notice);
        }
        if (confirmedAd(article)) {
            return new EndedPostException(CONFIRMED_AD, false);
        }
        var ended = skin.endedNotice(article);
        return ended == null ? new SecretPostException() : new EndedPostException(ended, true);
    }

    /** Only who saw the post could comment on it, so they did before it was made secret. */
    private boolean commented(Board board, ArticleHead article, Long viewerId) {
        return article.isSecret() && article.isSecretShared() && comments.hasCommented(board.getId(), article.getId(), viewerId);
    }

    /**
     * Whether someone else's post is on a board of own posts only, as its list has it: its notices are for everyone.
     * A reply there (from before the board was made so) is still open to whoever asked: the author of the thread.
     */
    private boolean othersOnly(Board board, ArticleHead article, Long viewerId) {
        return board.getListScope() == ListScope.OWN && !article.isNotice() && (viewerId == null || article.getDepth() == 0
                || !summaries.isThreadOf(board.getId(), article.getThreadNo(), viewerId));
    }
}
