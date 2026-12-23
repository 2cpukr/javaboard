package com.javaboard.controller.site;

import com.javaboard.controller.collection.SiteCollectionScreen;
import com.javaboard.security.SitePublicPages;
import com.javaboard.service.board.home.BoardHomeService;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

/**
 * The home page ({@code templates/index.html} in {@code layouts/default.html}), open to everyone: the newest posts
 * and a widget per board the visitor may read, or the 사이트 모음 the site settings choose ({@link SiteCollectionScreen});
 * the newest posts then stay at {@code /latest}. The sidebar shows a
 * login card or, once signed in, the account's profile card ({@link SiteLayoutAdvice}).
 */
@SitePage
@AnalyticsPage
public class HomePageController implements SitePublicPages {

    private static final String LATEST = "/latest";

    private final BoardHomeService boards;
    private final SiteCollectionScreen collections;

    public HomePageController(BoardHomeService boards, SiteCollectionScreen collections) {
        this.boards = boards;
        this.collections = collections;
    }

    @Override
    public List<String> paths() {
        return List.of(LATEST);
    }

    @GetMapping(value = "/", produces = MediaType.TEXT_HTML_VALUE)
    public String home(Authentication authentication, Model model) {
        return collections.firstPage(authentication, model).orElseGet(() -> latest(authentication, model));
    }

    @GetMapping(value = LATEST, produces = MediaType.TEXT_HTML_VALUE)
    public String latest(Authentication authentication, Model model) {
        model.addAttribute("home", boards.home(authentication));
        collections.addTabs(LATEST, authentication, model);
        return "index";
    }
}
