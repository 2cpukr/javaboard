package com.javaboard.service.post;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ListScope;
import com.javaboard.dto.board.ArticleListView;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.board.CategoryView;
import com.javaboard.dto.board.ListChoice;
import com.javaboard.dto.board.PostState;
import com.javaboard.dto.board.RowBadge;
import com.javaboard.dto.board.SellerGroup;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.BoardCategories;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.search.SearchQueries;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A board's list page, the same on the web ({@code BoardListModel}) and in the app ({@code AppBoardController}):
 * the checked search ({@link SearchQueries}), the page of posts without their text, and the skin's marks after the
 * titles ({@code BoardSkin.rowBadges}). Opening the board and checking the list permission stay with the caller.
 */
@Component
public class PostLister {

    /** The page, the search that ran (none when refused), the refusal to show ({@code null}: none), the marks
     *  the board's categories (empty: not used), whether its list offers "사진 글만" and the state it offers alone
     *  ("판매중만", {@code null}: none), and the group "일반판매" leaves out ({@code null}: not offered). */
    public record Listed(ArticleListView list, String refusal, Map<Long, RowBadge> badges,
                         List<CategoryView> categories, boolean photoFilter, PostState openState,
                         SellerGroup sellerGroup) {
    }

    private final ArticleQueryService articles;
    private final SearchQueries searchQueries;
    private final BoardSkins skins;
    private final BoardCategories categories;

    public PostLister(ArticleQueryService articles, SearchQueries searchQueries, BoardSkins skins,
                      BoardCategories categories) {
        this.categories = categories;
        this.articles = articles;
        this.searchQueries = searchQueries;
        this.skins = skins;
    }

    /** A 1:1 문의 board lists only one's own posts, so a visitor has to sign in first. */
    public static boolean signInFirst(Board board, Long viewerId) {
        return board.getListScope() == ListScope.OWN && viewerId == null;
    }

    /**
     * The list at this page for this search ({@link SearchQueries#board}), not recorded, narrowed to a category of the
     * board ({@code null} or one the board does not have: all) and, where the board offers it, to posts with a picture ({@code photos}),
     * and to what its check buttons say ({@code choice}; a state the board's skin does not have: all). Without the
     * right to read the posts, a search looks only in what the list shows: titles and authors.
     *
     * @throws com.javaboard.exception.SearchBusyException too many searches run at once
     */
    public Listed list(Board board, BoardPermissions permissions, int page, SearchQueries.Checked<ArticleSearch> checked,
                       Long category, boolean photos, ListChoice choice, Long viewerId) {
        var skin = skins.of(board.getSkin());
        var offered = categories.of(board);
        var within = offered.stream().map(CategoryView::id).filter(id -> Objects.equals(id, category)).findFirst().orElse(null);
        var sellers = skin.sellerGroup(board);
        var search = checked.search().readable(permissions.read()).in(within).photosOnly(photos && offersPhotos(board))
                .inState(skin.state(choice.state()).orElse(null)).general(choice.general() ? sellers : null);
        var list = search.active() ? articles.searched(board, page, search, viewerId, permissions.manage())
                : articles.list(board, page, search, viewerId, permissions.manage());
        return new Listed(list, checked.refusal(), skin.rowBadges(board, list), offered, offersPhotos(board),
                skin.states().stream().findFirst().orElse(null), sellers);
    }

    /** The board's list offers "사진 글만": turned on, and its posts are written with the post form. */
    public boolean offersPhotos(Board board) {
        return board.offersPhotoFilter() && skins.of(board.getSkin()).usesPostForm();
    }

    /** Records the list page's search in the search statistics (only searches that ran are kept). */
    public void record(Board board, Listed listed, int page, HttpServletRequest request, Authentication authentication) {
        searchQueries.recordBoard(board.getId(), listed.list().search(), page, listed.list().total(), request,
                authentication);
    }
}
