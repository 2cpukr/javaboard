package com.javaboard.controller.marketing;

import com.javaboard.controller.site.SitePage;
import com.javaboard.service.marketing.MarketingPageService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

/**
 * A marketing mailing's page for one member, opened from its message or notification without signing in: the body and
 * a 수신거부 button. Opening the page changes nothing (a link checker may open it); the button refuses.
 */
@Controller
@Hidden
@SitePage
public class MarketingPageController {

    /** The addresses, for the security rules (everyone may open them; the token is the proof). */
    public static final String[] PATHS = {"/marketing/*/*", "/marketing/*/*/unsubscribe"};

    private final MarketingPageService pages;

    public MarketingPageController(MarketingPageService pages) {
        this.pages = pages;
    }

    @GetMapping(value = "/marketing/{id}/{token}", produces = MediaType.TEXT_HTML_VALUE)
    public String page(@PathVariable Long id, @PathVariable String token, HttpServletRequest request, Model model) {
        model.addAttribute("mailing", pages.page(id, token, request.getRemoteAddr(), request.getHeader(HttpHeaders.USER_AGENT)));
        model.addAttribute("unsubscribeUrl", "/marketing/" + id + "/" + token + "/unsubscribe");
        return "marketing/page";
    }

    @PostMapping("/marketing/{id}/{token}/unsubscribe")
    public String unsubscribe(@PathVariable Long id, @PathVariable String token, HttpServletRequest request, Model model) {
        model.addAttribute("channel", pages.unsubscribe(id, token, request.getRemoteAddr(),
                request.getHeader(HttpHeaders.USER_AGENT)));
        return "marketing/unsubscribed";
    }
}
