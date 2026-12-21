package com.javaboard.controller.board;

import com.javaboard.controller.site.PrefetchRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.board.ArticleMoves;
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
 * page of its own with the matching status, offering to sign in when a visitor was refused. A post page that is not
 * found at the address of a post since moved to another board answers with a permanent redirect to it
 * ({@link ArticleMoves}). A page the browser only fetches ahead of a click ({@link PrefetchRequest}) is refused without
 * a page; the click itself then shows the reason.
 */
@ControllerAdvice(assignableTypes = {BoardReadController.class, ArticleWriteController.class, CommentController.class})
class BoardErrorAdvice {

    /** The post page's address pattern (BoardReadController.view). */
    static final String POST_PAGE = "/boards/{code}/{id}";

    private final ArticleMoves moves;

    BoardErrorAdvice(ArticleMoves moves) {
        this.moves = moves;
    }

    @ExceptionHandler(BusinessException.class)
    Object refused(BusinessException error, Authentication authentication, HttpServletRequest request,
                   HttpServletResponse response, Model model) {
        if (error.getStatus() == HttpStatus.NOT_FOUND && "GET".equals(request.getMethod())
                && POST_PAGE.equals(request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE))) {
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
        return show(error.getStatus().value(), error.getMessage(), authentication, response, model);
    }

    private String movedTo(HttpServletRequest request) {
        if (!(request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE) instanceof Map<?, ?> variables)) {
            return null;
        }
        try {
            return moves.newAddress(Long.valueOf(String.valueOf(variables.get("id")))).orElse(null);
        } catch (NumberFormatException malformed) {
            return null;
        }
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    String malformed(Authentication authentication, HttpServletResponse response, Model model) {
        return show(404, "글을 찾을 수 없습니다.", authentication, response, model);
    }

    private static String show(int status, String message, Authentication authentication, HttpServletResponse response,
                               Model model) {
        response.setStatus(status);
        model.addAttribute("message", message);
        model.addAttribute("offerSignIn", status == 403 && BoardPages.isVisitor(authentication));
        return "board/message";
    }
}
