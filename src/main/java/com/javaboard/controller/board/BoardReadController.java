package com.javaboard.controller.board;

import com.javaboard.service.board.share.PostShares;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.controller.notification.ShownNotifications;
import com.javaboard.controller.site.AnalyticsPage;
import com.javaboard.service.analytics.SiteAnalytics;
import com.javaboard.controller.site.PrefetchRequest;
import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.board.ClosedPostView;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.board.CommentPageLinks;
import com.javaboard.dto.board.BoardSummary;
import com.javaboard.dto.board.ListChoice;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.ArticleListPage;
import com.javaboard.service.board.ClosedPostException;
import com.javaboard.service.board.ArticleViews;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.OwnPosts;
import com.javaboard.service.boardtext.PostNotices;
import com.javaboard.service.post.PostPanels;
import com.javaboard.service.post.PostLister;
import com.javaboard.service.post.PostReader;
import com.javaboard.service.visitor.PreviewRequest;
import com.javaboard.service.visitor.VisitorIdentity;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;


/**
 * A board's list ({@code /boards/<code>}, with paging and search) and its posts ({@code /boards/<code>/<id>}), open
 * to whoever may READ the board, with its comments. A post's views are counted once a day per reader
 * ({@link ArticleViews}); reading needs no session. A post page the browser fetches before the click
 * ({@link PrefetchRequest}) counts no view; the page reports itself to {@link #SEEN_PATH} once it is shown.
 */
@SitePage
public class BoardReadController {

    /** Where a post page fetched ahead of the click reports that it is shown (site-ui/board.js, sendBeacon). */
    public static final String SEEN_PATH = "/boards/{code}/{id}/seen";

    private final BoardAccess access;
    private final PostReader posts;
    private final PostPanels panels;
    private final ShownNotifications notifications;
    private final BoardSkins skins;
    private final PostShares shares;
    private final BoardListModel lists;
    private final ArticleListPage listPage;
    private final OwnPosts ownPosts;
    private final PostNotices notices;

    public BoardReadController(BoardAccess access, PostReader posts, PostPanels panels, ShownNotifications notifications,
                               BoardSkins skins, PostShares shares, BoardListModel lists, ArticleListPage listPage, OwnPosts ownPosts,
                              PostNotices notices) {
        this.access = access;
        this.posts = posts;
        this.panels = panels;
        this.notifications = notifications;
        this.skins = skins;
        this.shares = shares;
        this.lists = lists;
        this.listPage = listPage;
        this.ownPosts = ownPosts;
        this.notices = notices;
    }

    @AnalyticsPage
    @GetMapping("/boards/{code}")
    public String list(@PathVariable String code, @RequestParam(defaultValue = "1") int page,
                       @RequestParam(required = false) ArticleSearch.Field field, @RequestParam(required = false) String q,
                       @RequestParam(required = false) Long category, @RequestParam(defaultValue = "false") boolean photos,
                       @RequestParam(required = false) String state, @RequestParam(defaultValue = "false") boolean general,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                       HttpServletRequest request, Model model) {
        var board = access.open(code);
        var permissions = access.permissions(authentication, board);
        BoardAccess.require(permissions.list(), "이 게시판의 목록을 볼 권한이 없습니다.");
        var skin = skins.of(board.getSkin());
        var base = "/boards/" + board.getCode();
        if (PostLister.signInFirst(board, BoardPages.userId(principal))) {
            // A 1:1 문의 board lists only one's own questions: sign in first, or ask in a 상담 문의 board's own form.
            return "redirect:" + (skin.writeForm() == null ? "/login" : base + "/" + skin.writeForm());
        }
        model.addAttribute("board", BoardSummary.of(board));
        model.addAttribute("permissions", permissions);
        lists.addPage(model, board, permissions, page, field, q, category, photos, new ListChoice(state, general), BoardPages.userId(principal), authentication, request);
        model.addAttribute("tabs", BoardPages.tabs(access.menu(authentication), board));
        return "board/list";
    }

    @AnalyticsPage
    @GetMapping("/boards/{code}/{id}")
    public String view(@PathVariable String code, @PathVariable Long id, @RequestParam(defaultValue = "1") int page,
                       @RequestParam(required = false) ArticleSearch.Field field, @RequestParam(required = false) String q,
                       @RequestParam(required = false) Long category, @RequestParam(defaultValue = "false") boolean photos,
                       @RequestParam(required = false) String state, @RequestParam(defaultValue = "false") boolean general,
                       @RequestParam(defaultValue = "1") int cpage, @RequestParam(name = "c", required = false) Long comment,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                       HttpServletRequest request, HttpServletResponse response, Model model) {
        var board = access.open(code);
        boolean ahead = PrefetchRequest.is(request);
        if (ahead && !posts.fetchableAhead(board)) {
            return PrefetchRequest.refuse(response);
        }
        // Google Analytics may get the board's name instead of the post's title (SiteAnalytics.sendsTitle).
        model.addAttribute("analyticsBoard", board.getName());
        model.addAttribute("analyticsPost", access.permissions(null, board).read()
                ? SiteAnalytics.PostKind.PUBLIC : SiteAnalytics.PostKind.MEMBERS_ONLY);
        if (!skins.of(board.getSkin()).postPages()) {
            // 한줄 게시판: a link to a post (search, notifications) opens the list page that holds it, at it.
            int at = listPage.of(board, id);
            return "redirect:/boards/" + board.getCode() + (at > 1 ? "?page=" + at : "") + "#line-" + id;
        }
        var permissions = access.permissions(authentication, board, id);
        var viewerId = BoardPages.userId(principal);
        // A visitor's post is checked without its text: the page may come from the kept copy and never read it.
        boolean administrator = BoardPages.isAdministrator(principal);
        PostReader.Opened opened;
        try {
            opened = posts.open(board, id, viewerId, permissions,
                    VisitorIdentity.of(request, authentication).filter(visitor -> !ahead && !PreviewRequest.is(request)).map(VisitorIdentity::key));
        } catch (ClosedPostException closed) {
            // A post closed to this viewer (a 구인 post past its date): only its title and the notice.
            model.addAttribute("board", BoardSummary.of(board));
            model.addAttribute("post", ClosedPostView.of(posts.closed(board, id, viewerId, permissions), closed.getMessage()));
            model.addAttribute("tabs", BoardPages.tabs(access.menu(authentication), board));
            return "board/closed";
        }
        permissions = permissions.on(opened.post().head());
        model.addAttribute("board", BoardSummary.of(board));
        model.addAttribute("permissions", permissions);
        var article = OriginalLinks.add(board, permissions, opened.article());
        model.addAttribute("article", article);
        model.addAttribute("reportSeen", ahead);
        if (article.secret()) {
            model.addAttribute("analyticsPost", SiteAnalytics.PostKind.SECRET);
        }
        var skin = skins.of(board.getSkin());
        model.addAttribute("skinComment", skin.commentFragment());
        model.addAttribute("skinCommentAction", skin.commentActionFragment());
        model.addAttribute("skinPost", skin.postFragment());
        model.addAttribute("rewardBox", skin.rewardBox(board, opened.post().head()).orElse(null));
        // Names on the page then write messages about this post (fragments/member :: name).
        model.addAttribute("messageAbout", skin.messagesNamePost() ? id : null);
        model.addAttribute("postForm", skin.usesPostForm());
        model.addAttribute("postNotice", notices.of(board));
        if (skin.hasPostExtras()) {
            model.addAllAttributes(skin.postExtras(board, opened.post().post().get(), viewerId));
        }
        if (permissions.manage()) {
            model.addAllAttributes(skin.managerExtras(board, opened.post().head()));
        }
        // A link to a comment (?c=) opens the comment page that holds it.
        var shown = panels.of(board, opened.post().head(), article.mine(), viewerId, administrator, permissions,
                BoardPages.postPath(board.getCode(), id), comment, cpage);
        model.addAttribute("poll", shown.poll());
        model.addAttribute("giveaway", shown.giveaway());
        model.addAttribute("attachments", shown.attachments());
        model.addAttribute("share", shares.of(board, article, shown.attachments()));
        model.addAttribute("comments", shown.comments());
        model.addAttribute("skinPicked", skin.pickedCommentFragment());
        model.addAttribute("pickedComment", panels.picked(board, opened.post().head(), skin.pickedComment(opened.post().head()),
                shown.comments(), viewerId, permissions));
        notifications.add(model, BoardPages.userId(principal), id, shown.comments());
        var search = new ArticleSearch(field, q).in(category).photosOnly(photos).inState(skin.state(state).orElse(null))
                .general(general ? skin.sellerGroup(board) : null);
        model.addAttribute("commentLinks", new CommentPageLinks(search, Math.max(page, 1)));
        model.addAttribute("votes", shown.votes());
        model.addAttribute("scrapped", shown.scrapped());
        model.addAttribute("own", ownPosts.of(board, opened.post().head(), viewerId, permissions));
        model.addAttribute("canLock", viewerId != null && permissions.moderate());
        model.addAttribute("canCopy", permissions.manage() && !access.managedBeside(authentication, board).isEmpty());
        model.addAttribute("noticeScopes", access.noticeScopes(authentication, board));
        model.addAttribute("noticeSiteLimited", !BoardAccess.topAdministrator(authentication));
        model.addAttribute("visitor", BoardPages.isVisitor(authentication));
        model.addAttribute("search", search);
        model.addAttribute("page", Math.max(page, 1));
        if (board.listsUnderPost() && permissions.list()) {
            lists.add(model, board, permissions, page, field, q, category, photos, new ListChoice(state, general), viewerId, authentication);
        }
        model.addAttribute("tabs", BoardPages.tabs(access.menu(authentication), board));
        return "board/view";
    }

    /** A post page fetched ahead of the click is shown now: its view counts like any other. */
    @PostMapping(SEEN_PATH)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void seen(@PathVariable String code, @PathVariable Long id,
                     @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                     HttpServletRequest request) {
        var board = access.open(code);
        VisitorIdentity.of(request, authentication).ifPresent(visitor -> posts.seen(board, id, BoardPages.userId(principal),
                access.permissions(authentication, board, id), visitor.key()));
    }
}
