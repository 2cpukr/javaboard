package com.javaboard.controller.board;

import com.javaboard.controller.site.PrefetchRequest;
import com.javaboard.controller.site.SiteLayoutModel;
import com.javaboard.exception.BusinessException;
import com.javaboard.exception.PostNotFoundException;
import com.javaboard.service.board.ArticleMoves;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.DeletedPosts;
import com.javaboard.service.board.EndedPostException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.view.RedirectView;

import java.util.Map;

/**
 * Shows why a board page cannot be used (no permission, no such board or post, a post that cannot be deleted) on a
 * page of its own with the matching status, offering to sign in when a visitor was refused and the board's list when the
 * post is over ({@link EndedPostException}). A post page that is not
 * found at the address of a post since moved to another board answers with a permanent redirect to it
 * ({@link ArticleMoves}), and that of a deleted post ({@link DeletedPosts}) says so on a page of its own; a number no
 * post ever had gets the plain page. A page the browser only fetches ahead of a click ({@link PrefetchRequest}) is
 * refused without a page; the click itself then shows the reason.
 */
@ControllerAdvice(assignableTypes = {BoardReadController.class, ArticleWriteController.class, CommentController.class,
        NewCommentsController.class, MarketRelistController.class})
class BoardErrorAdvice {

    /** The post page's address pattern (BoardReadController.view). */
    static final String POST_PAGE = "/boards/{code}/{id}";

    private final ArticleMoves moves;
    private final DeletedPosts deleted;
    private final BoardAccess access;

    BoardErrorAdvice(ArticleMoves moves, DeletedPosts deleted, BoardAccess access) {
        this.moves = moves;
        this.deleted = deleted;
        this.access = access;
    }

    @ExceptionHandler(BusinessException.class)
    Object refused(BusinessException error, Authentication authentication, HttpServletRequest request,
                   HttpServletResponse response, Model model) {
        boolean missingOnPostPage = error.getStatus() == HttpStatus.NOT_FOUND && "GET".equals(request.getMethod())
                && POST_PAGE.equals(request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE));
        if (missingOnPostPage) {
            var moved = movedTo(request);
            if (moved != null) {
                var redirect = new RedirectView(moved + (request.getQueryString() == null ? "" : "?" + request.getQueryString()), true);
                redirect.setStatusCode(HttpStatus.MOVED_PERMANENTLY);
                redirect.setExposeModelAttributes(false);
                // The visitor's query goes on as typed; braces in it are not variables to fill in.
                redirect.setExpandUriTemplateVariables(false);
                return new ModelAndView(redirect);
            }
        }
        if (PrefetchRequest.is(request)) {
            return PrefetchRequest.refuse(response);
        }
        if (missingOnPostPage && error instanceof PostNotFoundException && deleted.wasGiven(postId(request))) {
            return showDeleted(authentication, request, response, model);
        }
        if (error instanceof EndedPostException) {
            var board = access.open(pathVariable(request, "code"));
            if (access.permissions(authentication, board).list()) {
                model.addAttribute("listCode", board.getCode());
                model.addAttribute("listName", board.getName());
            }
        }
        var page = show(error.getStatus().value(), error.getMessage(), authentication, request, response, model);
        if (error instanceof EndedPostException ended && !ended.isForSomeMembers()) {
            model.addAttribute("offerSignIn", false);
        }
        return page;
    }

    private String movedTo(HttpServletRequest request) {
        return moves.newAddress(postId(request)).orElse(null);
    }

    /** The post number in the address; 0 (no post has it) when there is none. */
    private static long postId(HttpServletRequest request) {
        try {
            return Long.parseLong(pathVariable(request, "id"));
        } catch (NumberFormatException malformed) {
            return 0;
        }
    }

    private static String pathVariable(HttpServletRequest request, String name) {
        return request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE) instanceof Map<?, ?> variables
                ? String.valueOf(variables.get(name)) : "";
    }

    /** The page of a deleted post: on to its board's list, when the viewer may see that, or the home page. */
    private String showDeleted(Authentication authentication, HttpServletRequest request, HttpServletResponse response,
                               Model model) {
        var board = access.open(pathVariable(request, "code"));
        SiteLayoutModel.restore(request, model);
        response.setStatus(HttpStatus.NOT_FOUND.value());
        model.addAttribute("listCode", access.permissions(authentication, board).list() ? board.getCode() : null);
        return "board/deleted";
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    String malformed(Authentication authentication, HttpServletRequest request, HttpServletResponse response, Model model) {
        return show(404, "글을 찾을 수 없습니다.", authentication, request, response, model);
    }

    private static String show(int status, String message, Authentication authentication, HttpServletRequest request,
                               HttpServletResponse response, Model model) {
        SiteLayoutModel.restore(request, model);
        response.setStatus(status);
        model.addAttribute("message", message);
        model.addAttribute("offerSignIn", status == 403 && BoardPages.isVisitor(authentication));
        return "board/message";
    }
}
