package com.javaboard.controller.member;

import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.common.TextSearch;
import com.javaboard.dto.member.MyBoardActivity;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.ArticleScrapService;
import com.javaboard.service.board.MyBoardActivityService;
import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * The member's own posts ({@code /my/articles}), comments ({@code /my/comments}) and scraps ({@code /my/scraps},
 * each with a delete button, searched by title with {@code q}), members only like the rest of {@code /my/**};
 * {@code templates/my/activity.html}, filtered by {@code board}, and posts by {@code state} on a
 * board whose posts have one (중고장터).
 */
@SitePage
public class MyBoardActivityController {

    private final MyBoardActivityService activity;
    private final ArticleScrapService scraps;

    public MyBoardActivityController(MyBoardActivityService activity, ArticleScrapService scraps) {
        this.activity = activity;
        this.scraps = scraps;
    }

    @GetMapping("/my/articles")
    public String articles(@RequestParam(required = false) Long board, @RequestParam(required = false) String state,
                           @RequestParam(defaultValue = "1") int page,
                           Authentication authentication, Model model) {
        return show(model, "articles", activity.articles(authentication, userId(authentication), board, state, page));
    }

    @GetMapping("/my/comments")
    public String comments(@RequestParam(required = false) Long board, @RequestParam(defaultValue = "1") int page,
                           Authentication authentication, Model model) {
        return show(model, "comments", activity.comments(authentication, userId(authentication), board, page));
    }

    /** A search looks through the scraps of every board, whichever tab it was opened on. */
    @GetMapping("/my/scraps")
    public String scraps(@RequestParam(required = false) Long board, @RequestParam(required = false) String q,
                         @RequestParam(defaultValue = "1") int page, Authentication authentication, Model model) {
        var onBoard = TextSearch.normalize(q).isEmpty() ? board : null;
        return show(model, "scraps", activity.scraps(authentication, userId(authentication), onBoard, q, page));
    }

    /** Deletes one scrap and goes back to the same board tab, search and page (the page is clamped if it emptied). */
    @PostMapping("/my/scraps/{id}/delete")
    public String deleteScrap(@PathVariable Long id, @RequestParam(required = false) Long board,
                              @RequestParam(required = false) String q, @RequestParam(defaultValue = "1") int page,
                              Authentication authentication) {
        scraps.remove(id, userId(authentication));
        return "redirect:/my/scraps" + new MyBoardActivity.Filter(board, q).link(page);
    }

    private static Long userId(Authentication authentication) {
        return ((DatabaseUserPrincipal) authentication.getPrincipal()).getUserId();
    }

    private static String show(Model model, String kind, MyBoardActivity view) {
        model.addAttribute("kind", kind);
        model.addAttribute("activity", view);
        return "my/activity";
    }
}
