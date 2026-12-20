package com.javaboard.controller.site;

import com.javaboard.service.point.policy.PointPolicyPage;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.server.ResponseStatusException;

/** The point policy page, open to everyone while the point system is on (404 while it is off). */
@SitePage
@AnalyticsPage
public class PointPolicyPageController {

    private final PointPolicyPage page;

    public PointPolicyPageController(PointPolicyPage page) {
        this.page = page;
    }

    @GetMapping(value = PointPolicyPage.PATH, produces = MediaType.TEXT_HTML_VALUE)
    public String pointPolicy(Authentication authentication, Model model) {
        model.addAttribute("sections", page.view(authentication)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        model.addAttribute("pageTitle", PointPolicyPage.TITLE);
        return "point-policy";
    }
}
