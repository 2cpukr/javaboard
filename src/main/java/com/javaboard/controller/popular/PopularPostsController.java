package com.javaboard.controller.popular;

import com.javaboard.controller.site.AnalyticsPage;
import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.board.BoardMenu;
import com.javaboard.security.SitePublicPages;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.home.HomePopularPosts;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 인기글 ({@code /popular}, 인기 in a phone's row of board names): the newest popular posts of the boards the visitor may
 * list ({@link HomePopularPosts}, kept in memory a few minutes, so usually without a query), on one page, open to everyone.
 */
@SitePage
@AnalyticsPage
public class PopularPostsController implements SitePublicPages {

    private static final String PATH = "/popular";
    private static final int MOST = 50;

    private final HomePopularPosts popular;
    private final BoardAccess access;

    public PopularPostsController(HomePopularPosts popular, BoardAccess access) {
        this.popular = popular;
        this.access = access;
    }

    @GetMapping(value = PATH, produces = MediaType.TEXT_HTML_VALUE)
    public String popular(Authentication authentication, Model model) {
        var boards = access.menu(authentication).stream().flatMap(group -> group.boards().stream())
                .map(BoardMenu.Item::id).collect(Collectors.toSet());
        model.addAttribute("posts", popular.on(boards, MOST));
        return "board/popular";
    }

    @Override
    public List<String> paths() {
        return List.of(PATH);
    }
}
