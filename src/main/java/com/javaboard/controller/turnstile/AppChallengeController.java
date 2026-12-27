package com.javaboard.controller.turnstile;

import com.javaboard.config.PageContentSecurityPolicy;
import com.javaboard.security.turnstile.AppHumanCheck;
import com.javaboard.security.turnstile.TurnstileGate;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * The Turnstile check as the member app shows it in a web view while signing up ({@link AppHumanCheck}): Cloudflare's
 * widget alone, and once it passes the ticket the app sends with the sign-up.
 */
@Controller
@Hidden
public class AppChallengeController {

    private final TurnstileGate gate;
    private final AppHumanCheck check;

    public AppChallengeController(TurnstileGate gate, AppHumanCheck check) {
        this.gate = gate;
        this.check = check;
    }

    @GetMapping(value = AppHumanCheck.PAGE, produces = MediaType.TEXT_HTML_VALUE)
    public String show(HttpServletRequest request, Model model) {
        return page(check.needed() ? null : TurnstileGate.Outcome.PASSED, request, model);
    }

    @PostMapping(value = AppHumanCheck.PAGE, produces = MediaType.TEXT_HTML_VALUE)
    public String check(@RequestParam(name = "cf-turnstile-response", required = false) String token,
                        HttpServletRequest request, HttpServletResponse response, Model model) {
        return page(check.needed() ? gate.pass(request, response, token, check.strict()) : TurnstileGate.Outcome.PASSED,
                request, model);
    }

    /** {@code outcome} is what came of the check, {@code null} before it. */
    private String page(TurnstileGate.Outcome outcome, HttpServletRequest request, Model model) {
        if (outcome == TurnstileGate.Outcome.PASSED) {
            // Switched off in the meantime, any ticket does: the sign-up does not look at it.
            model.addAttribute("ticket", check.needed() ? check.issue(request) : "none");
        } else {
            PageContentSecurityPolicy.allowTurnstile(request);
            model.addAttribute("siteKey", gate.siteKey());
            model.addAttribute("turnstileScript", PageContentSecurityPolicy.TURNSTILE_SCRIPT);
        }
        model.addAttribute("failed", outcome == TurnstileGate.Outcome.REFUSED);
        model.addAttribute("unavailable", outcome == TurnstileGate.Outcome.UNAVAILABLE);
        return "app/challenge";
    }
}
