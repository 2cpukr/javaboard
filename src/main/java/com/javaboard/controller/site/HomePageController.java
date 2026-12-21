package com.javaboard.controller.site;

import com.javaboard.service.board.home.BoardHomeService;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * The home page ({@code templates/index.html} in {@code layouts/default.html}), open to everyone: the newest posts
 * and a widget per board the visitor may read. The sidebar shows a
 * login card or, once signed in, the account's profile card ({@link SiteLayoutAdvice}).
 */
@SitePage
@AnalyticsPage
public class HomePageController {

    private final BoardHomeService boards;

    public HomePageController(BoardHomeService boards) {
        this.boards = boards;
    }

    @GetMapping(value = "/", produces = MediaType.TEXT_HTML_VALUE)
    public String home(Authentication authentication, Model model) {
        model.addAttribute("home", boards.home(authentication));
        return "index";
    }
}
