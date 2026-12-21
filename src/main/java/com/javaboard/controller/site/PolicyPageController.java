package com.javaboard.controller.site;

import com.javaboard.security.SitePublicPages;
import java.util.List;
import com.javaboard.service.policy.PolicyDocumentService;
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

    public PolicyPageController(PolicyDocumentService policies) {
        this.policies = policies;
    }

    @GetMapping(value = PolicyDocuments.PAGES + "{id}", produces = MediaType.TEXT_HTML_VALUE)
    public String policy(@PathVariable String id, Model model) {
        model.addAttribute("policy", policies.find(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        return "policy";
    }

    /** The policy documents are for everyone to read. */
    @Override
    public List<String> paths() {
        return List.of(PolicyDocuments.PAGES + "*");
    }
}
