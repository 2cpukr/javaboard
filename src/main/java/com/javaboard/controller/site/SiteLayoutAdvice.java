package com.javaboard.controller.site;

import com.javaboard.dto.board.BoardMenu;
import com.javaboard.service.board.BoardAccess;
import java.util.List;
import com.javaboard.dto.member.MemberCardView;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.SignedInWith;
import com.javaboard.security.social.SocialProvider;
import com.javaboard.security.social.SocialProviders;
import com.javaboard.service.member.MemberCardService;
import com.javaboard.service.settings.ServiceTimeZone;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.time.Year;

/**
 * Supplies what the site layouts need to every {@link SitePage} controller: who is signed in (for the header menu and
 * the sidebar card), the boards the visitor may read (sidebar menu) and the footer's service time zone, current time and copyright year. Times follow the service time
 * zone, never the server's.
 */
@ControllerAdvice(annotations = SitePage.class)
public class SiteLayoutAdvice {

    private final MemberCardService memberCardService;
    private final ServiceTimeZone serviceTimeZone;
    private final BoardAccess boardAccess;
    private final SocialProviders socialProviders;

    public SiteLayoutAdvice(MemberCardService memberCardService, ServiceTimeZone serviceTimeZone, BoardAccess boardAccess,
                            SocialProviders socialProviders) {
        this.socialProviders = socialProviders;
        this.memberCardService = memberCardService;
        this.serviceTimeZone = serviceTimeZone;
        this.boardAccess = boardAccess;
    }

    /** The signed-in account for the header and sidebar, or {@code null} when nobody is signed in. */
    @ModelAttribute("siteMember")
    public MemberCardView siteMember(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof DatabaseUserPrincipal principal)) {
            return null;
        }
        return memberCardService.card(principal.getUserId(), principal.getAdminUserId() != null).orElse(null);
    }

    /** The SNS this browser was signed in with, for its mark on the profile card; {@code null} for a username. */
    @ModelAttribute("signedInWith")
    public SocialProvider signedInWith(Authentication authentication, HttpServletRequest request) {
        var method = authentication == null || request.getSession(false) == null ? null : SignedInWith.of(request).method();
        return method == null ? null : socialProviders.find(method).orElse(null);
    }

    /** The boards the visitor may read, by group, for the sidebar menu. */
    @ModelAttribute("siteBoards")
    public List<BoardMenu> siteBoards(Authentication authentication) {
        return boardAccess.menu(authentication);
    }

    @ModelAttribute("serviceTimeZone")
    public String serviceTimeZone() {
        return serviceTimeZone.zone().getId();
    }

    @ModelAttribute("copyrightYear")
    public int copyrightYear() {
        return Year.now(serviceTimeZone.zone()).getValue();
    }
}
