package com.javaboard.controller.admin.policy;

import com.javaboard.security.menu.AdminMenu;
import com.javaboard.controller.admin.AdminPage;
import com.javaboard.service.member.MarketingChannelAdmin;
import com.javaboard.service.policy.PolicyDocumentService;
import com.javaboard.service.policy.PolicyDocuments;
import com.javaboard.service.policy.PolicyHistory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

/**
 * The admin screen for the policy documents: one plain-text form per document that saves a draft and publishes it,
 * with its scheduled and earlier versions (policies API).
 */
@AdminMenu(value = "policies", label = "약관·방침", group = "사이트", order = 11,
        icon = "M12 3v17.25m0 0c-1.472 0-2.882.265-4.185.75M12 20.25c1.472 0 2.882.265 4.185.75M18.75 4.97A48.416 48.416 0 0 0 12 4.5c-2.291 0-4.545.16-6.75.47m13.5 0c1.01.143 2.01.317 3 .52m-3-.52 2.62 10.726c.122.499-.106 1.028-.589 1.202a5.988 5.988 0 0 1-2.031.352 5.988 5.988 0 0 1-2.031-.352c-.483-.174-.711-.703-.59-1.202L18.75 4.971Zm-16.5.52c.99-.203 1.99-.377 3-.52m0 0 2.62 10.726c.122.499-.106 1.028-.589 1.202a5.989 5.989 0 0 1-2.031.352 5.989 5.989 0 0 1-2.031-.352c-.483-.174-.711-.703-.59-1.202L5.25 4.971Z")
@AdminPage
public class PolicyPageAdminController {

    private final PolicyDocumentService policies;
    private final MarketingChannelAdmin marketingChannels;
    private final PolicyHistory history;

    public PolicyPageAdminController(PolicyDocumentService policies, MarketingChannelAdmin marketingChannels,
                                     PolicyHistory history) {
        this.policies = policies;
        this.marketingChannels = marketingChannels;
        this.history = history;
    }

    @GetMapping(value = "/admin/policies", produces = MediaType.TEXT_HTML_VALUE)
    public String policiesPage(Model model) {
        var all = policies.all();
        model.addAttribute("policies", all);
        model.addAttribute("policyStates", history.adminStates(all));
        model.addAttribute("maxLength", PolicyDocuments.MAX_LENGTH);
        model.addAttribute("marketingChannels", marketingChannels.all());
        return "admin/policies";
    }

    /**
     * A published version as the public page shows a document, for administrators only: the version list links the
     * earlier ones here (the current one is the public page itself).
     */
    @GetMapping(value = "/admin/policies/{id}/versions/{versionId}", produces = MediaType.TEXT_HTML_VALUE)
    public String versionPage(@PathVariable String id, @PathVariable long versionId, Model model) {
        var official = policies.find(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var version = history.content(id, versionId);
        model.addAttribute("policy", official.as(version.content(), version.from()));
        model.addAttribute("pastVersion", version);
        return "policy";
    }
}
