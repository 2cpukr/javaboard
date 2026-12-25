package com.javaboard.controller.board;

import com.javaboard.controller.site.AnalyticsPage;
import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.SitePublicPages;
import com.javaboard.service.board.RecentPosts;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * 최근 게시글 ({@code /recent}, "더보기" of the home page's box): the new posts of every board the visitor may list, page
 * by page ({@link RecentPosts}), open to everyone.
 */
@SitePage
@AnalyticsPage
public class RecentPostsController implements SitePublicPages {

    private static final String PATH = "/recent";

    private final RecentPosts posts;

    public RecentPostsController(RecentPosts posts) {
        this.posts = posts;
    }

    @GetMapping(value = PATH, produces = MediaType.TEXT_HTML_VALUE)
    public String recent(@RequestParam(defaultValue = "1") int page,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication, Model model) {
        model.addAttribute("recent", posts.page(authentication, BoardPages.userId(principal), page));
        model.addAttribute("pageLinks", ArticleSearch.NONE);
        return "board/recent";
    }

    @Override
    public List<String> paths() {
        return List.of(PATH);
    }
}
