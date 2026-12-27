package com.javaboard.controller.app.site;

import com.javaboard.controller.board.BoardPages;
import com.javaboard.dto.app.AppHomeView;
import com.javaboard.dto.app.AppRecentPage;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.app.AppBoardViews;
import com.javaboard.service.board.RecentPosts;
import com.javaboard.service.board.home.BoardHomeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The home page in the app ({@link BoardHomeService#appHome}) and the newest posts after its first ones, page by page
 * ({@link RecentPosts}, the web's /recent): open to everyone.
 */
@RestController
@Tag(name = "App - Home", description = "회원 앱: 첫 화면")
public class AppHomeController {

    public static final String PATH = "/api/v1/home";
    public static final String RECENT_PATH = "/api/v1/recent";

    private final BoardHomeService boards;
    private final RecentPosts recentPosts;
    private final AppBoardViews views;

    public AppHomeController(BoardHomeService boards, RecentPosts recentPosts, AppBoardViews views) {
        this.boards = boards;
        this.recentPosts = recentPosts;
        this.views = views;
    }

    @GetMapping(value = PATH, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "첫 화면", description = "목록을 볼 수 있는 게시판의 최근 글(recent), 인기글(popular), "
            + "게시판마다 가장 새 글(newest). 누구나")
    public AppHomeView home(@AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var viewerId = BoardPages.userId(principal);
        var home = boards.appHome(authentication);
        return new AppHomeView(views.posts(home.recent(), viewerId), views.posts(home.popular(), viewerId),
                views.posts(home.newest(), viewerId));
    }

    @GetMapping(value = RECENT_PATH, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "최근 게시글", description = "웹 /recent와 같음: 목록을 볼 수 있는 모든 게시판의 글을 새 글부터 한 쪽에 20개씩 "
            + "50쪽까지. page는 1부터. 누구나")
    public AppRecentPage recent(@RequestParam(defaultValue = "1") int page,
                                @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var viewerId = BoardPages.userId(principal);
        var listed = recentPosts.page(authentication, viewerId, page);
        return new AppRecentPage(views.posts(listed.posts(), viewerId), listed.navigation().current(),
                listed.navigation().total());
    }
}
