package com.javaboard.controller.board;

import com.javaboard.controller.FormErrors;
import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.board.CommentForm;
import com.javaboard.dto.board.CommentPageLinks;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.comment.CommentMedia;
import com.javaboard.service.board.comment.CommentService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import com.javaboard.dto.board.PostLinks;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.function.Supplier;

/**
 * The comment forms under a post, for signed-in members only (SecurityConfig). Each goes back to the post: to the
 * saved comment, or to the form with what was typed and why it was refused (flash attributes {@code commentError},
 * {@code commentRefused}, {@code commentDraft}, {@code commentSecret}, {@code commentParent}, {@code commentEditing}).
 * A new comment with a photo or a video link is sent by site-ui/comment-media.js, which asks for JSON and stays on the
 * page when it is refused.
 */
@SitePage
public class CommentController {

    private final BoardAccess access;
    private final CommentService service;
    private final CommentMedia media;

    public CommentController(BoardAccess access, CommentService service, CommentMedia media) {
        this.media = media;
        this.access = access;
        this.service = service;
    }

    /** Where the comment that was sent is now ({@code address}), or why it was refused ({@code error}). */
    public record CommentResult(String address, String error) {
    }

    @PostMapping("/boards/{code}/{id}/comments")
    public String write(@PathVariable String code, @PathVariable Long id, @Valid @ModelAttribute CommentForm form,
                        BindingResult result, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                        Authentication authentication, RedirectAttributes flash) {
        return show(written(code, id, form, result, principal, authentication), flash, code, id, form, null);
    }

    @PostMapping(value = "/boards/{code}/{id}/comments", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<CommentResult> writeInPlace(@PathVariable String code, @PathVariable Long id,
                                                      @Valid @ModelAttribute CommentForm form, BindingResult result,
                                                      @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                                      Authentication authentication, HttpServletRequest request) {
        var saved = written(code, id, form, result, principal, authentication);
        return ResponseEntity.status(saved.status()).body(new CommentResult(saved.commentId() == null ? null
                : request.getContextPath() + PostLinks.comment(code, id, saved.commentId()), saved.error()));
    }

    private Saved written(String code, Long id, CommentForm form, BindingResult result, DatabaseUserPrincipal principal,
                          Authentication authentication) {
        var board = access.open(code);
        var permissions = access.permissions(authentication, board);
        BoardAccess.require(permissions.read(), "이 게시판의 글을 볼 권한이 없습니다.");
        return save(result, () -> {
            media.readShortLink(board, form);
            return service.write(board, id, principal.getUserId(), form, permissions, permissions.manage());
        });
    }

    @PostMapping("/boards/{code}/{id}/comments/{commentId}/edit")
    public String edit(@PathVariable String code, @PathVariable Long id, @PathVariable Long commentId,
                       @Valid @ModelAttribute CommentForm form, BindingResult result,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                       RedirectAttributes flash) {
        var board = access.open(code);
        BoardAccess.require(access.permissions(authentication, board).read(), "이 게시판의 글을 볼 권한이 없습니다.");
        var saved = save(result, () -> {
            service.edit(board, id, commentId, principal.getUserId(), form);
            return commentId;
        });
        return show(saved, flash, code, id, form, commentId);
    }

    /**
     * Goes back to the comment page it was deleted on ({@code cpage}); the flash attribute {@code commentDeleted} lets
     * site-ui/comments.js keep the reader at its place there.
     */
    @PostMapping("/boards/{code}/{id}/comments/{commentId}/delete")
    public String delete(@PathVariable String code, @PathVariable Long id, @PathVariable Long commentId,
                         @RequestParam(defaultValue = "1") int cpage,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                         RedirectAttributes flash) {
        var board = access.open(code);
        var permissions = access.permissions(authentication, board);
        BoardAccess.require(permissions.read(), "이 게시판의 글을 볼 권한이 없습니다.");
        service.delete(board, id, commentId, principal.getUserId(), permissions);
        flash.addFlashAttribute("commentDeleted", commentId);
        return "redirect:" + BoardPages.postPath(code, id) + new CommentPageLinks(ArticleSearch.NONE, 1).link(cpage);
    }

    /** Makes a comment secret or not (its author on a board that lets authors choose, or a moderator). */
    @PostMapping("/boards/{code}/{id}/comments/{commentId}/secret")
    public String secret(@PathVariable String code, @PathVariable Long id, @PathVariable Long commentId,
                         @RequestParam boolean secret, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                         Authentication authentication) {
        var board = access.open(code);
        var permissions = access.permissions(authentication, board, id);
        BoardAccess.require(permissions.read(), "이 게시판의 글을 볼 권한이 없습니다.");
        service.markSecret(board, id, commentId, principal.getUserId(), secret,
                permissions.moderate());
        return "redirect:" + PostLinks.comment(code, id, commentId);
    }

    /** The saved comment, or the status and reason of a refusal that belongs on the form. */
    private record Saved(Long commentId, HttpStatus status, String error) {
    }

    private static Saved save(BindingResult result, Supplier<Long> save) {
        if (result.hasErrors()) {
            return new Saved(null, HttpStatus.BAD_REQUEST, result.getAllErrors().getFirst().getDefaultMessage());
        }
        try {
            return new Saved(save.get(), HttpStatus.OK, null);
        } catch (BusinessException e) {
            if (!FormErrors.shownOnForm(e) && !CommentMedia.shownOnForm(e)) {
                throw e;
            }
            return new Saved(null, e.getStatus(), e.getMessage());
        }
    }

    /** Shows the comment, or goes back to the form that was sent with the reason. */
    private static String show(Saved saved, RedirectAttributes flash, String code, Long articleId, CommentForm form,
                               Long editing) {
        if (saved.commentId() != null) {
            return "redirect:" + PostLinks.comment(code, articleId, saved.commentId());
        }
        flash.addFlashAttribute("commentError", saved.error());
        flash.addFlashAttribute("commentRefused", true);
        flash.addFlashAttribute("commentDraft", form.getContent());
        flash.addFlashAttribute("commentSecret", form.isSecret());
        flash.addFlashAttribute("commentParent", form.getParentId());
        flash.addFlashAttribute("commentEditing", editing);
        var at = editing != null ? editing : form.getParentId();
        return "redirect:" + (at != null ? PostLinks.comment(code, articleId, at)
                : BoardPages.postPath(code, articleId) + "#comment-form");
    }
}
