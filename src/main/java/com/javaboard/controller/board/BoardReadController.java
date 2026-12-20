package com.javaboard.controller.board;

import com.javaboard.service.board.share.PostShares;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.controller.site.AnalyticsPage;
import com.javaboard.service.analytics.SiteAnalytics;
import com.javaboard.controller.site.SitePage;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ListScope;
import com.javaboard.dto.board.ClosedPostView;
import com.javaboard.dto.board.PostNotice;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.board.CommentPageLinks;
import com.javaboard.dto.board.BoardSummary;
import com.javaboard.service.attachment.AttachmentQueryService;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.ArticleViewQuery;
import com.javaboard.service.board.ArticleReading;
import com.javaboard.service.board.ClosedPostException;
import com.javaboard.service.board.ArticleViews;
import com.javaboard.service.board.ArticleScrapService;
import com.javaboard.service.board.ArticleVoteService;
import com.javaboard.service.giveaway.GiveawayBoards;
import com.javaboard.service.giveaway.GiveawayQueryService;
import com.javaboard.service.poll.PollQueryService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.GlobalNotices;
import com.javaboard.service.board.CommentQueryService;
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
    private final ArticleQueryService articles;
    private final ArticleViews views;
    private final CommentQueryService comments;
    private final SearchQueries searchQueries;
    private final ArticleVoteService votes;
    private final PollQueryService polls;
    private final GiveawayQueryService giveaways;
    private final GiveawayBoards giveawayBoards;
    private final AttachmentQueryService attachments;
    private final ArticleReading reading;
    private final BoardSkins skins;
    private final ArticleScrapService scraps;
    private final PostShares shares;
    private final ArticleViewQuery viewer;
    private final GlobalNotices globalNotices;

    public BoardReadController(BoardAccess access, ArticleQueryService articles, ArticleViews views,
                               CommentQueryService comments, SearchQueries searchQueries, ArticleVoteService votes,
                               PollQueryService polls, GiveawayQueryService giveaways, GiveawayBoards giveawayBoards,
                               AttachmentQueryService attachments,
                               ArticleReading reading, BoardSkins skins, ArticleScrapService scraps,
                               PostShares shares, ArticleViewQuery viewer, GlobalNotices globalNotices) {
        this.globalNotices = globalNotices;
        this.viewer = viewer;
        this.shares = shares;
        this.scraps = scraps;
        this.reading = reading;
        this.skins = skins;
        this.attachments = attachments;
        this.votes = votes;
        this.polls = polls;
        this.giveaways = giveaways;
        this.giveawayBoards = giveawayBoards;
        this.access = access;
        this.articles = articles;
        this.views = views;
        this.comments = comments;
        this.searchQueries = searchQueries;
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
        var checked = searchQueries.board(field, q);
        var search = checked.search();
        model.addAttribute("searchRefusal", checked.refusal());
        model.addAttribute("board", BoardSummary.of(board));
        model.addAttribute("permissions", permissions);
        var list = articles.list(board, page, search, BoardPages.userId(principal),
                permissions.manage());
        model.addAttribute("list", list);
        model.addAttribute("globalNotices", globalNotices.on(board, authentication, search.active()));
        model.addAttribute("skinList", skin.listFragment());
        model.addAttribute("writePath", skin.writePath(base));
        model.addAllAttributes(skin.listExtras(board, list, permissions));
        searchQueries.recordBoard(board.getId(), search, page, list.total(), request, authentication);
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
            // 한줄 게시판: a link to a post (search, notifications) opens the list at it.
            return "redirect:/boards/" + board.getCode() + "#line-" + id;
        }
        var permissions = access.permissions(authentication, board);
        var viewerId = BoardPages.userId(principal);
        boolean moderator = permissions.manage();
        // A visitor's post is checked without its text: the page may come from the kept copy and never read it.
        ArticleReading.OpenedPost opened;
        try {
            opened = reading.openPage(board, id, viewerId, BoardPages.isAdministrator(principal), permissions);
        } catch (ClosedPostException closed) {
            // A post closed to this viewer (a 구인 post past its date): only its title and the notice.
            model.addAttribute("board", BoardSummary.of(board));
            model.addAttribute("post", ClosedPostView.of(viewer.view(board, id, viewerId, permissions), closed.getMessage()));
            model.addAttribute("tabs", BoardPages.tabs(access.menu(authentication), board));
            return "board/closed";
        }
        VisitorIdentity.of(request, authentication).ifPresent(reader -> views.count(reader.key(), opened.head(), viewerId));
        model.addAttribute("board", BoardSummary.of(board));
        model.addAttribute("permissions", permissions);
        var article = viewer.view(board, opened, viewerId, permissions);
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
            model.addAllAttributes(skin.postExtras(board, opened.post().get(), viewerId));
        }
        model.addAttribute("poll", polls.panel(id, viewerId, article.mine(), permissions));
        // Only on boards that allow giveaways or have some: other posts pay no query for it.
        model.addAttribute("giveaway", giveawayBoards.mayHave(board)
                ? giveaways.panel(id, viewerId, article.mine(), permissions) : null);
        var files = attachments.ofPost(board, id, BoardPages.postPath(board.getCode(), id), permissions);
        model.addAttribute("attachments", files);
        model.addAttribute("share", shares.of(board, article, files));
        // A link to a comment (?comment=) opens the comment page that holds it.
        int commentPage = comment != null ? comments.pageOf(board, id, comment) : cpage;
        model.addAttribute("comments", comments.of(board, id, viewerId, moderator, permissions, commentPage));
        model.addAttribute("commentLinks", new CommentPageLinks(new ArticleSearch(field, q), Math.max(page, 1)));
        model.addAttribute("votes", board.getVoting().any() ? votes.panel(board, id, viewerId) : null);
        model.addAttribute("scrapped", scraps.state(board, id, viewerId, BoardPages.isAdministrator(principal)));
        model.addAttribute("canLock", viewerId != null && permissions.manage());
        model.addAttribute("noticeScopes", access.noticeScopes(authentication, board));
        model.addAttribute("noticeSiteLimited", !BoardAccess.topAdministrator(authentication));
        model.addAttribute("visitor", BoardPages.isVisitor(authentication));
        model.addAttribute("search", new ArticleSearch(field, q));
        model.addAttribute("page", Math.max(page, 1));
        model.addAttribute("tabs", BoardPages.tabs(access.menu(authentication), board));
        return "board/view";
    }
}
