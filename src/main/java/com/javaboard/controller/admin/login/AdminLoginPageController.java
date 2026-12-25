package com.javaboard.controller.admin.login;

import com.javaboard.security.LandingPageSuccessHandler;
import com.javaboard.security.LockPeriod;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.RequestParam;
import com.javaboard.controller.admin.AdminPage;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * The administrators' sign-in page ({@code templates/admin/login.html}), apart from the members' {@code /login}: the
 * username form only (Spring Security handles the submit), no SNS buttons or sign-up link. Failures come back as
 * {@code ?error=true}, or {@code ?error=locked} while sign-in attempts are refused; {@code ?logout} after logging out.
 * {@code ?next=/admin/members} (from an admin page asked for without a sign-in) brings the administrator back to it.
 */
@AdminPage
public class AdminLoginPageController {

    @GetMapping(value = "/admin/login", produces = MediaType.TEXT_HTML_VALUE)
    public String loginPage(@RequestParam(required = false) String minutes, @RequestParam(required = false) String next,
                            HttpServletRequest request, Model model) {
        if (next != null) {
            LandingPageSuccessHandler.returnAfterAdminSignIn(request, next);
        }
        model.addAttribute("lockMessage", LockPeriod.message(minutes));
        return "admin/login";
    }
}
