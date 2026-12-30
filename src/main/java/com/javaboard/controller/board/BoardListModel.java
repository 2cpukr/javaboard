package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.board.CategoryView;
import com.javaboard.dto.board.ListChoice;
import com.javaboard.exception.SearchBusyException;
import com.javaboard.service.answer.BoardAnswers;
import com.javaboard.service.board.notice.GlobalNotices;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.member.icon.MemberIconSettings;
import com.javaboard.service.post.PostLister;
import com.javaboard.service.search.SearchQueries;
import jakarta.servlet.http.HttpServletRequest;
import com.javaboard.service.board.ListChoices;
import com.javaboard.service.board.WritePlaces;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

import java.util.List;
import java.util.stream.Collectors;

/**
 * What a board's list box ({@code board/list-box :: box}) needs, for the list page and for the list under a post
 * (게시판 설정 "글 아래 목록"). The rows are summaries without the text, from the visitors' copy for visitors.
 */
@Component
public class BoardListModel {

    private final PostLister lister;
    private final SearchQueries searchQueries;
    private final GlobalNotices globalNotices;
    private final BoardSkins skins;
    private final MemberIconSettings iconSettings;
    private final WritePlaces writePlaces;
    private final ListChoices choices;
    private final BoardAnswers answers;

    public BoardListModel(PostLister lister, SearchQueries searchQueries, GlobalNotices globalNotices,
                          BoardSkins skins, MemberIconSettings iconSettings, WritePlaces writePlaces, ListChoices choices,
                          BoardAnswers answers) {
        this.answers = answers;
        this.choices = choices;
        this.writePlaces = writePlaces;
        this.lister = lister;
        this.searchQueries = searchQueries;
        this.globalNotices = globalNotices;
        this.skins = skins;
        this.iconSettings = iconSettings;
    }

    /** {@link #add} for the list's own page, which records the search that ran ({@link PostLister#record}). */
    public void addPage(Model model, Board board, BoardPermissions permissions, int page, ArticleSearch.Field field,
                        String q, Long category, boolean photos, ListChoice choice, Long viewerId, Authentication authentication, HttpServletRequest request) {
        lister.record(board, add(model, board, permissions, page, field, q, category, photos, choice, viewerId, authentication),
                page, request, authentication);
    }

    /** Adds the list at this page, search and category ({@code null}: all), posts with a picture only or all, and check buttons, to the model and returns it. */
    public PostLister.Listed add(Model model, Board board, BoardPermissions permissions, int page,
                                 ArticleSearch.Field field, String q, Long category, boolean photos, ListChoice choice, Long viewerId, Authentication authentication) {
        // A member's list opens as they left its check buttons.
        var listed = list(board, permissions, page, searchQueries.board(field, q), category, photos,
                choice.or(choices.of(board, viewerId)), viewerId);
        var list = listed.list();
        model.addAttribute("searchRefusal", listed.refusal());
        // A refused search leaves what was typed in the box, to be put right.
        model.addAttribute("searchTyped", listed.refusal() == null ? null : q);
        model.addAttribute("list", list);
        model.addAttribute("rowBadges", listed.badges());
        model.addAttribute("photoFilter", listed.photoFilter());
        model.addAttribute("openState", listed.openState());
        model.addAttribute("sellerGroup", listed.sellerGroup());
        model.addAttribute("keepsChecks", viewerId != null);
        model.addAttribute("categories", listed.categories());
        model.addAttribute("categoryNames", listed.categories().stream()
                .collect(Collectors.toMap(CategoryView::id, CategoryView::name)));
        // Like the board's own notices (ArticleQueryService.list): above the first page of the list, not of a search.
        boolean narrowed = list.search().active() || !list.search().withNotices();
        model.addAttribute("globalNotices", list.navigation().hasPrevious() ? List.of()
                : globalNotices.on(board, authentication, narrowed));
        var skin = skins.of(board.getSkin());
        // Names on the rows then write messages about their post (fragments/member :: name).
        model.addAttribute("messagesNamePost", skin.messagesNamePost());
        // The author's column has room for an icon and a nickname (site.css .with-icon-names).
        model.addAttribute("iconNames", skin.namesBesideIcons() && iconSettings.enabled());
        model.addAttribute("rewardColumn", skin.rewardColumn(board));
        model.addAttribute("skinList", skin.listFragment());
        model.addAttribute("writePath", skin.writePath("/boards/" + board.getCode()));
        // A visitor's 글쓰기 leads to the sign-in page and on to writing.
        model.addAttribute("signInToWrite", writePlaces.afterSignIn(board, permissions, viewerId));
        model.addAttribute("answerOffer", answers.offer(board, permissions, listed, viewerId).orElse(null));
        model.addAllAttributes(skin.listExtras(board, list, permissions));
        return listed;
    }

    /** A search that found no turn or took too long shows the plain list with the reason, like one refused for its words. */
    private PostLister.Listed list(Board board, BoardPermissions permissions, int page,
                                   SearchQueries.Checked<ArticleSearch> checked, Long category, boolean photos, ListChoice choice, Long viewerId) {
        try {
            return lister.list(board, permissions, page, checked, category, photos, choice, viewerId);
        } catch (SearchBusyException busy) {
            return lister.list(board, permissions, 1, new SearchQueries.Checked<>(new ArticleSearch(checked.search().field(), null),
                    busy.getMessage()), category, photos, choice, viewerId);
        }
    }
}
