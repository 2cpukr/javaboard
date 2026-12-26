package com.javaboard.controller.board;

import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.ArticleScrapService;
import com.javaboard.service.board.BoardAccess;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * The scrap button of a post (signed-in members, SecurityConfig), kept or taken back: in place for site-ui/board.js
 * (JSON), or back to the post with the list page and search in its address, with {@code scrapError} when it was refused.
 */
@SitePage
public class ArticleScrapController {

    private final BoardAccess access;
    private final ArticleScrapService scraps;

    public ArticleScrapController(BoardAccess access, ArticleScrapService scraps) {
        this.access = access;
        this.scraps = scraps;
    }

    /** Whether the member keeps the post now and what was done ({@code message}), or why it was refused ({@code error}). */
    public record ScrapResult(boolean scrapped, String message, String error) {
    }

    @PostMapping("/boards/{code}/{id}/scrap")
    public String scrap(@PathVariable String code, @PathVariable Long id, @RequestParam(defaultValue = "1") int page,
                        @RequestParam(required = false) ArticleSearch.Field field, @RequestParam(required = false) String q,
                        @RequestParam(required = false) Long category, @RequestParam(defaultValue = "false") boolean photos,
                        @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                        RedirectAttributes flash) {
        var result = keep(code, id, principal, authentication);
        if (result.error() != null) {
            flash.addFlashAttribute("scrapError", result.error());
        }
        return back(code, id, page, field, q, category, photos);
    }

    @PostMapping(value = "/boards/{code}/{id}/scrap", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<ScrapResult> scrapInPlace(@PathVariable String code, @PathVariable Long id,
                                                    @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                                    Authentication authentication) {
        var result = keep(code, id, principal, authentication);
        return ResponseEntity.status(result.error() == null ? HttpStatus.OK : HttpStatus.CONFLICT).body(result);
    }

    @PostMapping("/boards/{code}/{id}/scrap/delete")
    public String unscrap(@PathVariable String code, @PathVariable Long id, @RequestParam(defaultValue = "1") int page,
                          @RequestParam(required = false) ArticleSearch.Field field, @RequestParam(required = false) String q,
                          @RequestParam(required = false) Long category, @RequestParam(defaultValue = "false") boolean photos,
                          @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        takeBack(code, id, principal);
        return back(code, id, page, field, q, category, photos);
    }

    @PostMapping(value = "/boards/{code}/{id}/scrap/delete", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ScrapResult unscrapInPlace(@PathVariable String code, @PathVariable Long id,
                                      @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return takeBack(code, id, principal);
    }

    /** Keeps the post; a refusal comes back as {@code error} (a missing post is still a 404). */
    private ScrapResult keep(String code, Long id, DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.open(code);
        try {
            scraps.scrap(board, id, BoardPages.memberId(principal), access.permissions(authentication, board));
            return new ScrapResult(true, "스크랩했습니다.", null);
        } catch (BusinessException e) {
            if (e.getStatus() == HttpStatus.NOT_FOUND) {
                throw e;
            }
            return new ScrapResult(false, null, e.getMessage());
        }
    }

    private ScrapResult takeBack(String code, Long id, DatabaseUserPrincipal principal) {
        access.open(code);
        var memberId = BoardPages.memberId(principal);
        if (memberId != null) {
            scraps.unscrap(id, memberId);
        }
        return new ScrapResult(false, "스크랩을 취소했습니다.", null);
    }

    private static String back(String code, Long id, int page, ArticleSearch.Field field, String q,
                               Long category, boolean photos) {
        return "redirect:" + BoardPages.postPath(code, id) + new ArticleSearch(field, q).in(category).photosOnly(photos).link(page) + "#scrap";
    }
}
