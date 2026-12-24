package com.javaboard.controller.site;

import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.LandingPageSuccessHandler;
import com.javaboard.security.LockPeriod;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.io.IOException;

/**
 * The sign-in page ({@code templates/login.html}) for members and administrators: the username form (Spring Security
 * handles the submit) and the SNS buttons. Failures come back as {@code ?error=true}, {@code ?error=locked} while
 * sign-in attempts are refused, or {@code ?error=social...} from an SNS sign-in. {@code ?next=/boards/free/12} (added
 * to the login links by site-ui/common.js) brings the member back to that page of this site once signed in. A member who
 * is signed in already (in another tab, or going back in the browser) goes on to that page and is not asked again.
 */
@SitePage
public class LoginPageController {

    @GetMapping(value = "/login", produces = MediaType.TEXT_HTML_VALUE)
    public String loginPage(@RequestParam(required = false) String minutes, @RequestParam(required = false) String left,
                            @RequestParam(required = false) String next,
                            @AuthenticationPrincipal DatabaseUserPrincipal signedIn, HttpServletRequest request,
                            HttpServletResponse response, Model model) throws IOException {
        if (signedIn != null && signedIn.getAdminUserId() == null) {
            response.sendRedirect(request.getContextPath() + LandingPageSuccessHandler.goOnTo(next));
            return null;
        }
        if (next != null) {
            LandingPageSuccessHandler.returnAfterSignIn(request, next);
        }
        model.addAttribute("lockMessage", LockPeriod.message(minutes));
        model.addAttribute("lockWarning", LockPeriod.warning(left, minutes).orElse(null));
        return "login";
    }
}
