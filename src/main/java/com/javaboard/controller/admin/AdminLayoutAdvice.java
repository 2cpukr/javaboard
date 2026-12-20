package com.javaboard.controller.admin;

import com.javaboard.security.CheckedAccount;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.security.menu.AdminMenuInterceptor;
import com.javaboard.service.system.AdminAlerts;
import com.javaboard.service.system.SystemStatusService;
import com.javaboard.service.settings.ServiceTimeZone;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Supplies what the admin layout needs to every {@link AdminPage} controller.
 */
@ControllerAdvice(annotations = AdminPage.class)
public class AdminLayoutAdvice {

    private final ServiceTimeZone serviceTimeZone;
    private final AdminAlerts alerts;
    private final AdminMenuAccess menuAccess;

    private final List<AdminHelpLinks.Link> helpLinks;

    public AdminLayoutAdvice(ServiceTimeZone serviceTimeZone, AdminAlerts alerts, AdminMenuAccess menuAccess,
                             @Value("${javaboard.admin.help-links:}") String helpLinks) {
        this.serviceTimeZone = serviceTimeZone;
        this.alerts = alerts;
        this.menuAccess = menuAccess;
        this.helpLinks = AdminHelpLinks.parse(helpLinks);
    }

    /** The sidebar's "도움말" links ({@code javaboard.admin.help-links}): the manual, installing, FAQ. */
    @ModelAttribute("adminHelpLinks")
    public List<AdminHelpLinks.Link> adminHelpLinks() {
        return helpLinks;
    }

    /**
     * How many admin alerts no administrator has confirmed, for the layout's banner; 0 for an administrator who may not
     * open the system status screen, where they are confirmed. The count is cached ({@code AdminAlerts.openCount}).
     */
    @ModelAttribute("openAdminAlerts")
    public long openAdminAlerts(Authentication authentication) {
        if (authentication == null || !menuAccess.canRead(SystemStatusService.MENU)) {
            return 0;
        }
        return alerts.openCount();
    }

    @ModelAttribute("adminName")
    public String adminName(Authentication authentication) {
        return authentication == null ? "" : authentication.getName();
    }

    /**
     * Whether the signed-in administrator has OTP set up, for the header's "OTP" link (struck through with "미설정"
     * when not). Read by this request's session check, so it costs no query of its own; unknown counts as set up.
     */
    @ModelAttribute("adminOtpEnabled")
    public boolean adminOtpEnabled(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof DatabaseUserPrincipal principal)) {
            return true;
        }
        return CheckedAccount.of(principal.getUserId()).map(CheckedAccount::otpEnabled).orElse(true);
    }

    /** The zone the page's times are shown in (the {@code site.time_zone} setting), e.g. {@code Asia/Seoul}. */
    @ModelAttribute("serviceTimeZone")
    public String serviceTimeZone() {
        return serviceTimeZone.zone().getId();
    }

    /**
     * Whether the administrator may only look at this page's menu: the layout then hides every control marked
     * {@code data-manage} and admin/common-ui/read-only.js locks the page's forms. Changes are refused (403) anyway.
     */
    @ModelAttribute("adminReadOnly")
    public boolean adminReadOnly(HttpServletRequest request) {
        return Boolean.TRUE.equals(request.getAttribute(AdminMenuInterceptor.READ_ONLY));
    }

    /** Loads the CSRF token now, so the XSRF-TOKEN cookie is set before the page's script sends API requests. */
    @ModelAttribute
    public void loadCsrfToken(HttpServletRequest request) {
        if (request.getAttribute(CsrfToken.class.getName()) instanceof CsrfToken token) {
            token.getToken();
        }
    }
}
