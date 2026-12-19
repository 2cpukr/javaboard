package com.javaboard.controller.message;

import com.javaboard.controller.site.SitePage;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.MessageAuthorizationManager;
import com.javaboard.service.message.MessageQueryService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * The signed-in account's unread message count for the site pages' ✉ link ({@code unreadMessages}); {@code null}
 * for visitors and the top administrator, who has no messages ({@link MessageAuthorizationManager}). Other
 * administrator accounts send and receive messages like members.
 */
@ControllerAdvice(annotations = SitePage.class)
public class MessageBadgeAdvice {

    private final MessageQueryService queries;

    public MessageBadgeAdvice(MessageQueryService queries) {
        this.queries = queries;
    }

    /**
     * Whether a name's member menu offers "쪽지 보내기" ({@code messageMenu}): to everyone who has messages, and to
     * visitors (the message window asks them to sign in first); not to the top administrator.
     */
    @ModelAttribute("messageMenu")
    public boolean messageMenu(Authentication authentication) {
        return !(authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal)
                || MessageAuthorizationManager.usesMessages(authentication);
    }

    @ModelAttribute("unreadMessages")
    public Long unreadMessages(Authentication authentication) {
        if (MessageAuthorizationManager.usesMessages(authentication)
                && authentication.getPrincipal() instanceof DatabaseUserPrincipal principal) {
            return queries.unreadCount(principal.getUserId());
        }
        return null;
    }
}
