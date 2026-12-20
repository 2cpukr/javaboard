package com.javaboard.controller.board;

import com.javaboard.service.board.share.PostShares;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.controller.site.AnalyticsPage;
import com.javaboard.service.analytics.SiteAnalytics;
import com.javaboard.controller.site.SitePage;
import com.javaboard.domain.board.ListScope;
import com.javaboard.dto.board.ClosedPostView;
import com.javaboard.dto.board.PostNotice;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.board.CommentPageLinks;
import com.javaboard.dto.board.BoardSummary;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.ArticleListPage;
import com.javaboard.service.board.ClosedPostException;
import com.javaboard.service.board.ArticleViews;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.post.PostPanels;
import com.javaboard.service.post.PostReader;
import com.javaboard.service.search.SearchQueries;
import com.javaboard.service.visitor.VisitorIdentity;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;


/**
 * A board's list ({@code /boards/<code>}, with paging and search) and its posts ({@code /boards/<code>/<id>}), open
 * to whoever may READ the board, with its comments. A post's views are counted once a day per reader
 * ({@link ArticleViews}); reading needs no session.
 */
@SitePage
public class BoardReadController {

    private final BoardAccess access;
    private final PostReader posts;
    private final PostPanels panels;
    private final SearchQueries searchQueries;
    private final BoardSkins skins;
    private final PostShares shares;
    private final BoardListModel lists;
    private final ArticleListPage listPage;

    public BoardReadController(BoardAccess access, PostReader posts, PostPanels panels, SearchQueries searchQueries,
                               BoardSkins skins, PostShares shares, BoardListModel lists, ArticleListPage listPage) {
        this.access = access;
        this.posts = posts;
        this.panels = panels;
        this.searchQueries = searchQueries;
        this.skins = skins;
        this.shares = shares;
        this.lists = lists;
        this.listPage = listPage;
    }

    @AnalyticsPage
    @GetMapping("/boards/{code}")
    public String list(@PathVariable String code, @RequestParam(defaultValue = "1") int page,
                       @RequestParam(required = false) ArticleSearch.Field field, @RequestParam(required = false) String q,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                       HttpServletRequest request, Model model) {
        var board = access.open(code);
        var permissions = access.permissions(authentication, board);
        BoardAccess.require(permissions.list(), "이 게시판의 목록을 볼 권한이 없습니다.");
        var skin = skins.of(board.getSkin());
        var base = "/boards/" + board.getCode();
        if (board.getListScope() == ListScope.OWN && principal == null) {
            // A 1:1 문의 board lists only one's own questions: sign in first, or ask in a 상담 문의 board's own form.
            return "redirect:" + (skin.writeForm() == null ? "/login" : base + "/" + skin.writeForm());
        }
        model.addAttribute("board", BoardSummary.of(board));
        model.addAttribute("permissions", permissions);
        var list = lists.add(model, board, permissions, page, field, q, BoardPages.userId(principal), authentication);
        searchQueries.recordBoard(board.getId(), list.search(), page, list.total(), request, authentication);
        model.addAttribute("tabs", BoardPages.tabs(access.menu(authentication), board));
        return "board/list";
    }

    @AnalyticsPage
    @GetMapping("/boards/{code}/{id}")
    public String view(@PathVariable String code, @PathVariable Long id, @RequestParam(defaultValue = "1") int page,
                       @RequestParam(required = false) ArticleSearch.Field field, @RequestParam(required = false) String q,
                       @RequestParam(defaultValue = "1") int cpage, @RequestParam(required = false) Long comment,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                       HttpServletRequest request, Model model) {
        var board = access.open(code);
        // Google Analytics may get the board's name instead of the post's title (SiteAnalytics.sendsTitle).
        model.addAttribute("analyticsBoard", board.getName());
        model.addAttribute("analyticsPost", access.permissions(null, board).read()
                ? SiteAnalytics.PostKind.PUBLIC : SiteAnalytics.PostKind.MEMBERS_ONLY);
        if (!skins.of(board.getSkin()).postPages()) {
            // 한줄 게시판: a link to a post (search, notifications) opens the list page that holds it, at it.
            int at = listPage.of(board, id);
            return "redirect:/boards/" + board.getCode() + (at > 1 ? "?page=" + at : "") + "#line-" + id;
        }
        var permissions = access.permissions(authentication, board);
        var viewerId = BoardPages.userId(principal);
        // A visitor's post is checked without its text: the page may come from the kept copy and never read it.
        boolean administrator = BoardPages.isAdministrator(principal);
        PostReader.Opened opened;
        try {
            opened = posts.open(board, id, viewerId, administrator, permissions,
                    VisitorIdentity.of(request, authentication).map(VisitorIdentity::key));
        } catch (ClosedPostException closed) {
            // A post closed to this viewer (a 구인 post past its date): only its title and the notice.
            model.addAttribute("board", BoardSummary.of(board));
            model.addAttribute("post", ClosedPostView.of(posts.closed(board, id, viewerId, permissions), closed.getMessage()));
            model.addAttribute("tabs", BoardPages.tabs(access.menu(authentication), board));
            return "board/closed";
        }
        model.addAttribute("board", BoardSummary.of(board));
        model.addAttribute("permissions", permissions);
        var article = opened.article();
        model.addAttribute("article", article);
        if (article.secret()) {
            model.addAttribute("analyticsPost", SiteAnalytics.PostKind.SECRET);
        }
        var skin = skins.of(board.getSkin());
        model.addAttribute("skinComment", skin.commentFragment());
        model.addAttribute("skinPost", skin.postFragment());
        model.addAttribute("postForm", skin.usesPostForm());
        model.addAttribute("postNotice", PostNotice.of(board));
        if (skin.hasPostExtras()) {
            model.addAllAttributes(skin.postExtras(board, opened.post().post().get(), viewerId));
        }
        // A link to a comment (?comment=) opens the comment page that holds it.
        var shown = panels.of(board, id, article.mine(), viewerId, administrator, permissions,
                BoardPages.postPath(board.getCode(), id), comment, cpage);
        model.addAttribute("poll", shown.poll());
        model.addAttribute("giveaway", shown.giveaway());
        model.addAttribute("attachments", shown.attachments());
        model.addAttribute("share", shares.of(board, article, shown.attachments()));
        model.addAttribute("comments", shown.comments());
        model.addAttribute("commentLinks", new CommentPageLinks(new ArticleSearch(field, q), Math.max(page, 1)));
        model.addAttribute("votes", shown.votes());
        model.addAttribute("scrapped", shown.scrapped());
        model.addAttribute("canLock", viewerId != null && permissions.manage());
        model.addAttribute("noticeScopes", access.noticeScopes(authentication, board));
        model.addAttribute("noticeSiteLimited", !BoardAccess.topAdministrator(authentication));
        model.addAttribute("visitor", BoardPages.isVisitor(authentication));
        model.addAttribute("search", new ArticleSearch(field, q));
        model.addAttribute("page", Math.max(page, 1));
        if (board.listsUnderPost() && permissions.list()) {
            lists.add(model, board, permissions, page, field, q, viewerId, authentication);
        }
        model.addAttribute("tabs", BoardPages.tabs(access.menu(authentication), board));
        return "board/view";
    }
}
