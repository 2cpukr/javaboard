package com.javaboard.service.post;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ListScope;
import com.javaboard.dto.board.ArticleListView;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.board.RowBadge;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.search.SearchQueries;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * A board's list page, the same on the web ({@code BoardListModel}) and in the app ({@code AppBoardController}):
 * the checked search ({@link SearchQueries}), the page of posts without their text, and the skin's marks after the
 * titles ({@code BoardSkin.rowBadges}). Opening the board and checking the list permission stay with the caller.
 */
@Component
public class PostLister {

    /** The page, the search that ran (none when refused), the refusal to show ({@code null}: none) and the marks. */
    public record Listed(ArticleListView list, String refusal, Map<Long, RowBadge> badges) {
    }

    private final ArticleQueryService articles;
    private final SearchQueries searchQueries;
    private final BoardSkins skins;

    public PostLister(ArticleQueryService articles, SearchQueries searchQueries, BoardSkins skins) {
        this.articles = articles;
        this.searchQueries = searchQueries;
        this.skins = skins;
    }

    /** A 1:1 문의 board lists only one's own posts, so a visitor has to sign in first. */
    public static boolean signInFirst(Board board, Long viewerId) {
        return board.getListScope() == ListScope.OWN && viewerId == null;
    }

    /** The list at this page for this search ({@link SearchQueries#board}), not recorded. */
    public Listed list(Board board, BoardPermissions permissions, int page, SearchQueries.Checked<ArticleSearch> checked,
                       Long viewerId) {
        var list = articles.list(board, page, checked.search(), viewerId, permissions.manage());
        return new Listed(list, checked.refusal(), skins.of(board.getSkin()).rowBadges(board, list));
    }

    /** Records the list page's search in the search statistics (only searches that ran are kept). */
    public void record(Board board, Listed listed, int page, HttpServletRequest request, Authentication authentication) {
        searchQueries.recordBoard(board.getId(), listed.list().search(), page, listed.list().total(), request,
                authentication);
    }
}
