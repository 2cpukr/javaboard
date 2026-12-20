package com.javaboard.controller.site;

import com.javaboard.security.SitePublicPages;
import java.util.List;
import com.javaboard.service.presence.CurrentVisitors;
import com.javaboard.service.settings.ServiceTimeZone;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.time.Year;

/**
 * The footer's contents alone ({@code fragments/footer :: content}), for a site whose footer is folded on phones and
 * left out of a phone's page ({@link PhoneRequest}): the page's button fetches this when the visitor opens the footer
 * (site-ui/common.js, {@code data-fold-src}). Not a {@link SitePage}: it draws no layout, so it reads neither the
 * member card nor the board menu, and it does not count as a visit (the page already did). Browsers keep it a minute.
 */
@Controller
public class SiteFooterController implements SitePublicPages {

    public static final String PATH = "/site-footer";

    private final ServiceTimeZone serviceTimeZone;
    private final CurrentVisitors currentVisitors;

    public SiteFooterController(ServiceTimeZone serviceTimeZone, CurrentVisitors currentVisitors) {
        this.serviceTimeZone = serviceTimeZone;
        this.currentVisitors = currentVisitors;
    }

    @GetMapping(value = PATH, produces = MediaType.TEXT_HTML_VALUE)
    public String footer(Model model, HttpServletResponse response) {
        model.addAttribute("serviceTimeZone", serviceTimeZone.zone().getId());
        model.addAttribute("copyrightYear", Year.now(serviceTimeZone.zone()).getValue());
        model.addAttribute("currentVisitors", currentVisitors.current());
        response.setHeader("Cache-Control", "private, max-age=60");
        return "fragments/footer :: content";
    }

    /** The folded footer's contents are for every visitor. */
    @Override
    public List<String> paths() {
        return List.of(PATH);
    }
}
