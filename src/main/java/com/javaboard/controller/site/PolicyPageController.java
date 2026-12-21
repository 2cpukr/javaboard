package com.javaboard.controller.site;

import com.javaboard.security.SitePublicPages;
import java.util.List;
import com.javaboard.dto.policy.PolicyDocumentView;
import com.javaboard.service.policy.PolicyDocumentService;
import com.javaboard.service.policy.PolicyHistory;
import com.javaboard.service.policy.PolicyDocuments;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

/** The public policy pages ({@code /legal/terms}, {@code /legal/privacy}, ...), linked from the footer. */
@SitePage
@AnalyticsPage
public class PolicyPageController implements SitePublicPages {

    private final PolicyDocumentService policies;
    private final PolicyHistory history;

    public PolicyPageController(PolicyDocumentService policies, PolicyHistory history) {
        this.policies = policies;
        this.history = history;
    }

    @GetMapping(value = PolicyDocuments.PAGES + "{id}", produces = MediaType.TEXT_HTML_VALUE)
    public String policy(@PathVariable String id, Model model) {
        model.addAttribute("policy", policies.find(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        history.upcomingDay(id).ifPresent(day -> model.addAttribute("upcomingDay", day));
        return "policy";
    }

    /** A version published to take effect later, readable before its day (linked from the current page's notice). */
    @GetMapping(value = PolicyDocuments.PAGES + "{id}/upcoming", produces = MediaType.TEXT_HTML_VALUE)
    public String upcoming(@PathVariable String id, Model model) {
        var official = policies.find(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var upcoming = history.upcoming(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("policy", new PolicyDocumentView(official.id(), official.title(), upcoming.content(),
                upcoming.from(), official.consent(), official.consentLabel(), official.enabled()));
        model.addAttribute("upcomingPage", true);
        return "policy";
    }

    /** The policy documents are for everyone to read. */
    @Override
    public List<String> paths() {
        return List.of(PolicyDocuments.PAGES + "*", PolicyDocuments.PAGES + "*/upcoming");
    }
}
