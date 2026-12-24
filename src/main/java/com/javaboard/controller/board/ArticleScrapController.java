package com.javaboard.controller.board;

import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.ArticleScrapService;
import com.javaboard.service.board.BoardAccess;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * The scrap button of a post (signed-in members, SecurityConfig): 스크랩 keeps it, 스크랩 취소 takes it back; back to
 * the post with the list page and search it was opened from, with {@code scrapError} when it was refused.
 */
@SitePage
public class ArticleScrapController {

    private final BoardAccess access;
    private final ArticleScrapService scraps;

    public ArticleScrapController(BoardAccess access, ArticleScrapService scraps) {
        this.access = access;
        this.scraps = scraps;
    }

    @PostMapping("/boards/{code}/{id}/scrap")
    public String scrap(@PathVariable String code, @PathVariable Long id, @RequestParam(defaultValue = "1") int page,
                        @RequestParam(required = false) ArticleSearch.Field field, @RequestParam(required = false) String q,
                       @RequestParam(required = false) Long category, @RequestParam(defaultValue = "false") boolean photos,
                        @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                        RedirectAttributes flash) {
        var board = access.open(code);
        try {
            scraps.scrap(board, id, BoardPages.memberId(principal), access.permissions(authentication, board));
        } catch (BusinessException e) {
            if (e.getStatus() == HttpStatus.NOT_FOUND) {
                throw e;
            }
            flash.addFlashAttribute("scrapError", e.getMessage());
        }
        return back(code, id, page, field, q, category, photos);
    }

    @PostMapping("/boards/{code}/{id}/scrap/delete")
    public String unscrap(@PathVariable String code, @PathVariable Long id, @RequestParam(defaultValue = "1") int page,
                          @RequestParam(required = false) ArticleSearch.Field field, @RequestParam(required = false) String q,
                       @RequestParam(required = false) Long category, @RequestParam(defaultValue = "false") boolean photos,
                          @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        access.open(code);
        var memberId = BoardPages.memberId(principal);
        if (memberId != null) {
            scraps.unscrap(id, memberId);
        }
        return back(code, id, page, field, q, category, photos);
    }

    private static String back(String code, Long id, int page, ArticleSearch.Field field, String q,
                               Long category, boolean photos) {
        return "redirect:" + BoardPages.postPath(code, id) + new ArticleSearch(field, q, category, photos).link(page) + "#scrap";
    }
}
