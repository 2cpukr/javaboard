package com.javaboard.controller.notification;

import com.javaboard.controller.site.SitePage;
import com.javaboard.domain.notification.NotificationChannel;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.notification.NotificationChannelService;
import com.javaboard.service.notification.NotificationGroupService;
import com.javaboard.service.notification.NotificationQueryService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * For signed-in members on site pages: the unread notification count ({@code unreadNotifications}, shown in the
 * sidebar card and on the member page) and, on the first page they open after signing in, {@code loginAlert} (how
 * many unread ones are of the kinds they want to be told about) when there are any and they keep the login alert on. Visitors and administrators get
 * neither. The alert is offered once per session; the message window and the notifications page do not use it up.
 */
@ControllerAdvice(annotations = SitePage.class)
public class NotificationAdvice {

    static final String ALERT_OFFERED = NotificationAdvice.class.getName() + ".alertOffered";

    private final NotificationQueryService queries;
    private final NotificationChannelService channels;
    private final NotificationGroupService groups;

    public NotificationAdvice(NotificationQueryService queries, NotificationChannelService channels,
                              NotificationGroupService groups) {
        this.queries = queries;
        this.channels = channels;
        this.groups = groups;
    }

    @ModelAttribute
    public void notifications(Authentication authentication, HttpServletRequest request, Model model) {
        if (!(authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal principal
                && principal.getAdminUserId() == null)) {
            return;
        }
        long unread = queries.unreadCount(principal.getUserId());
        model.addAttribute("unreadNotifications", unread);
        if (offersAlert(request)) {
            request.getSession().setAttribute(ALERT_OFFERED, Boolean.TRUE);
            if (unread > 0 && channels.isOn(principal.getUserId(), NotificationChannel.LOGIN_ALERT)) {
                long announced = groups.unreadAnnounced(principal.getUserId());
                model.addAttribute("loginAlert", announced > 0 ? announced : null);
            }
        }
    }

    /** A full page shown for the first time this session (not a form post, the message window or the notifications). */
    private static boolean offersAlert(HttpServletRequest request) {
        var path = request.getRequestURI().substring(request.getContextPath().length());
        var session = request.getSession(false);
        return "GET".equals(request.getMethod()) && !path.startsWith("/messages") && !path.startsWith("/notifications")
                && (session == null || session.getAttribute(ALERT_OFFERED) == null);
    }
}
