package com.javaboard.controller.board;

import com.javaboard.controller.site.SitePage;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.linksummary.RemovedLinkSummaries;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** The × of a link's summary in the member's own post: the post shows the link's address again. */
@SitePage
public class LinkSummaryController {

    private final BoardAccess access;
    private final RemovedLinkSummaries summaries;

    public LinkSummaryController(BoardAccess access, RemovedLinkSummaries summaries) {
        this.access = access;
        this.summaries = summaries;
    }

    @PostMapping("/boards/{code}/{id}/link-summary/remove")
    public String remove(@PathVariable String code, @PathVariable Long id, @RequestParam String address,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        summaries.remove(access.openReadable(code, authentication), id, principal.getUserId(), address);
        return "redirect:" + BoardPages.postPath(code, id);
    }
}
