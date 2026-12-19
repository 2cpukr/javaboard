package com.javaboard.controller.message;

import com.javaboard.controller.site.SitePage;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.message.MessageQueryService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * The signed-in account's unread message count for the site pages' ✉ link ({@code unreadMessages}); {@code null}
 * for visitors. Administrator accounts send and receive messages like members.
 */
@ControllerAdvice(annotations = SitePage.class)
public class MessageBadgeAdvice {

    private final MessageQueryService queries;

    public MessageBadgeAdvice(MessageQueryService queries) {
        this.queries = queries;
    }

    @ModelAttribute("unreadMessages")
    public Long unreadMessages(Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal principal) {
            return queries.unreadCount(principal.getUserId());
        }
        return null;
    }
}
