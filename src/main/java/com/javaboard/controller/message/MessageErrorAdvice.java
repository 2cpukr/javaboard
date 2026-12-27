package com.javaboard.controller.message;

import com.javaboard.exception.BusinessException;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;
import org.springframework.validation.BindException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Shows why a message page cannot be used (someone else's message, one already removed) in the popup, with its status. */
@ControllerAdvice(assignableTypes = {MessagePageController.class, MessageWriteController.class, MessageBlockController.class})
class MessageErrorAdvice {

    private final MessageBadgeAdvice badge;

    MessageErrorAdvice(MessageBadgeAdvice badge) {
        this.badge = badge;
    }

    @ExceptionHandler(BusinessException.class)
    String refused(BusinessException error, Authentication authentication, HttpServletResponse response, Model model) {
        if (error.getStatus() == HttpStatus.TOO_MANY_REQUESTS) {
            // Not yet, but the other tabs are theirs to go on to.
            model.addAttribute("tabs", "write");
            model.addAttribute("unreadMessages", badge.unreadMessages(authentication));
        }
        return show(error.getStatus().value(), error.getMessage(), response, model);
    }

    /** An address with a value of the wrong kind (a message id, or a page or search field: {@code MessagePlace}). */
    @ExceptionHandler({MethodArgumentTypeMismatchException.class, BindException.class})
    String malformed(HttpServletResponse response, Model model) {
        return show(404, "쪽지를 찾을 수 없습니다.", response, model);
    }

    private static String show(int status, String message, HttpServletResponse response, Model model) {
        response.setStatus(status);
        model.addAttribute("error", message);
        return "messages/message";
    }
}
