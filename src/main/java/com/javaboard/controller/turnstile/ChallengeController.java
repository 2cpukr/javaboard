package com.javaboard.controller.turnstile;

import com.javaboard.config.PageContentSecurityPolicy;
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
import org.springframework.web.servlet.view.RedirectView;

/**
 * The Cloudflare Turnstile check page ({@value TurnstileGate#CHALLENGE}): Cloudflare's widget, then back to
 * {@code next} with a pass. {@code strict=1} marks a place that takes only a real pass: while Cloudflare cannot
 * answer it says to try again later instead of giving the short pass. A page of its own, not a site page, so the site-wide check never sends it to itself; it
 * alone may load Cloudflare's script ({@link PageContentSecurityPolicy#allowTurnstile}).
 */
@Controller
@Hidden
public class ChallengeController {

    private final TurnstileGate gate;

    public ChallengeController(TurnstileGate gate) {
        this.gate = gate;
    }

    @GetMapping(value = TurnstileGate.CHALLENGE, produces = MediaType.TEXT_HTML_VALUE)
    public Object challenge(@RequestParam(required = false) String next, @RequestParam(defaultValue = "false") boolean strict,
                            HttpServletRequest request, Model model) {
        var target = TurnstileGate.safeNext(next);
        if (!gate.active() || gate.passed(request, strict)) {
            return back(target);
        }
        return page(target, strict, null, request, model);
    }

    @PostMapping(TurnstileGate.CHALLENGE)
    public Object check(@RequestParam(required = false) String next, @RequestParam(defaultValue = "false") boolean strict,
                        @RequestParam(name = "cf-turnstile-response", required = false) String token,
                        HttpServletRequest request, HttpServletResponse response, Model model) {
        var target = TurnstileGate.safeNext(next);
        if (!gate.active()) {
            return back(target);
        }
        var outcome = gate.pass(request, response, token, strict);
        if (outcome == TurnstileGate.Outcome.PASSED) {
            return back(target);
        }
        return page(target, strict, outcome, request, model);
    }

    /**
     * Sends the browser to {@code target} as it is: a visitor's {@code next} may hold braces, which a
     * {@code "redirect:"} view name would read as variables to fill in (and fail on).
     */
    private static RedirectView back(String target) {
        var view = new RedirectView(target, true);
        view.setExpandUriTemplateVariables(false);
        view.setExposeModelAttributes(false);
        return view;
    }

    /** The check page; {@code outcome} is why it is shown again (refused, or Cloudflare unavailable), or null. */
    private String page(String next, boolean strict, TurnstileGate.Outcome outcome, HttpServletRequest request, Model model) {
        PageContentSecurityPolicy.allowTurnstile(request);
        model.addAttribute("next", next);
        model.addAttribute("strict", strict);
        model.addAttribute("siteKey", gate.siteKey());
        model.addAttribute("turnstileScript", PageContentSecurityPolicy.TURNSTILE_SCRIPT);
        model.addAttribute("failed", outcome == TurnstileGate.Outcome.REFUSED);
        model.addAttribute("unavailable", outcome == TurnstileGate.Outcome.UNAVAILABLE);
        return "challenge";
    }
}
