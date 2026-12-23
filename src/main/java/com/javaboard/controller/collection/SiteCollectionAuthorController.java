package com.javaboard.controller.collection;

import com.javaboard.controller.board.BoardPages;
import com.javaboard.controller.site.SitePage;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.collection.site.SiteCollectionTakedowns;
import com.javaboard.service.collection.site.SiteCollections;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** An author's "글 내리기 요청" and "다시 허용" on their own post; both go back to the post. */
@SitePage
@RequestMapping("/my/site-collections")
public class SiteCollectionAuthorController {

    private final BoardAccess access;
    private final SiteCollectionTakedowns takedowns;

    public SiteCollectionAuthorController(BoardAccess access, SiteCollectionTakedowns takedowns) {
        this.access = access;
        this.takedowns = takedowns;
    }

    @PostMapping("/takedown")
    public String takeDown(@RequestParam String board, @RequestParam Long id,
                           @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        var opened = access.open(board);
        takedowns.takeDown(principal.getUserId(), opened, id);
        return back(opened.getCode(), id);
    }

    @PostMapping("/allow")
    public String allow(@RequestParam String board, @RequestParam Long id,
                        @AuthenticationPrincipal DatabaseUserPrincipal principal, RedirectAttributes flash) {
        var opened = access.open(board);
        takedowns.allow(principal.getUserId(), opened, id);
        flash.addFlashAttribute("siteCollectionAllowed", true);
        return back(opened.getCode(), id);
    }

    /** A manager's notification of a request leads on to their screen; for anyone else there is nothing here. */
    @GetMapping("/requests")
    public String requests(@AuthenticationPrincipal DatabaseUserPrincipal principal) {
        if (!takedowns.isManager(principal.getUserId())) {
            throw SiteCollections.missing();
        }
        return "redirect:/admin/my-collection?tab=requests";
    }

    private static String back(String code, Long id) {
        return "redirect:" + BoardPages.postPath(code, id) + "#site-collection-note";
    }
}
