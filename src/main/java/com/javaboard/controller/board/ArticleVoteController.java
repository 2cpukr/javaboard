package com.javaboard.controller.board;

import com.javaboard.controller.site.SitePage;
import com.javaboard.domain.board.VoteType;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.board.ArticleVotes;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.ArticleVoteService;
import com.javaboard.service.board.BoardAccess;
import org.springframework.dao.DataIntegrityViolationException;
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
 * The recommend (추천) and not-recommend (비추천) buttons of a post, for signed-in members only (SecurityConfig). Goes
 * back to the post's votes with what happened ({@code voteMessage}) or why it was refused ({@code voteError}),
 * keeping the list page and search the post was opened from. The post page's script (site-ui/board.js) sends the same
 * form asking for JSON instead, so a vote changes the buttons and counts without loading the page again.
 */
@SitePage
public class ArticleVoteController {

    private final BoardAccess access;
    private final ArticleVoteService votes;

    public ArticleVoteController(BoardAccess access, ArticleVoteService votes) {
        this.access = access;
        this.votes = votes;
    }

    @PostMapping("/boards/{code}/{id}/vote")
    public String vote(@PathVariable String code, @PathVariable Long id, @RequestParam VoteType type,
                       @RequestParam(defaultValue = "1") int page,
                       @RequestParam(required = false) ArticleSearch.Field field, @RequestParam(required = false) String q,
                       @RequestParam(required = false) Long category, @RequestParam(defaultValue = "false") boolean photos,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                       RedirectAttributes flash) {
        var result = cast(code, id, type, principal, authentication, false);
        flash.addFlashAttribute(result.error() == null ? "voteMessage" : "voteError",
                result.error() == null ? result.message() : result.error());
        return "redirect:" + BoardPages.postPath(code, id) + new ArticleSearch(field, q).in(category).photosOnly(photos).link(page) + "#votes";
    }

    /**
     * What the vote did ({@code message}) and the buttons as they are now ({@code votes}), or why it was refused
     * ({@code error}; with {@code votes} too when another request of the member's was handled first).
     */
    public record VoteResult(String message, ArticleVotes votes, String error) {
    }

    @PostMapping(value = "/boards/{code}/{id}/vote", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<VoteResult> voteInPlace(@PathVariable String code, @PathVariable Long id, @RequestParam VoteType type,
                                                  @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                                  Authentication authentication) {
        var result = cast(code, id, type, principal, authentication, true);
        return ResponseEntity.status(result.error() == null ? HttpStatus.OK : HttpStatus.CONFLICT).body(result);
    }

    /** Casts the vote; a refusal comes back as {@code error} (a missing post is still a 404). */
    private VoteResult cast(String code, Long id, VoteType type, DatabaseUserPrincipal principal,
                            Authentication authentication, boolean withPanel) {
        var board = access.open(code);
        try {
            var message = votes.vote(board, id, principal.getUserId(), type, access.permissions(authentication, board));
            return new VoteResult(message, withPanel ? votes.panel(board, id, principal.getUserId()) : null, null);
        } catch (BusinessException e) {
            if (e.getStatus() == HttpStatus.NOT_FOUND) {
                throw e;
            }
            // A double click lost to its own first request: the buttons as that one left them, so the page shows the truth.
            var now = withPanel && e.getStatus() == HttpStatus.CONFLICT ? votes.panel(board, id, principal.getUserId()) : null;
            return new VoteResult(null, now, e.getMessage());
        } catch (DataIntegrityViolationException e) {
            // A double click raced its own first vote; the first one counted.
            return new VoteResult(null, withPanel ? votes.panel(board, id, principal.getUserId()) : null,
                    "이미 처리 중입니다. 잠시 후 다시 확인해 주세요.");
        }
    }
}
