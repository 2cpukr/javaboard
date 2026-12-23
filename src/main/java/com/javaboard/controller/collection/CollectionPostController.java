package com.javaboard.controller.collection;

import com.javaboard.controller.board.BoardPages;
import com.javaboard.controller.site.SitePage;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.collection.CollectionDirectory;
import com.javaboard.service.collection.CollectionItems;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** The "모음에 넣기" and "모음에서 빼기" buttons of the member's own post; both go back to the post. */
@SitePage
@RequestMapping("/my/collection/posts")
public class CollectionPostController {

    private final BoardAccess access;
    private final CollectionItems items;
    private final CollectionDirectory collections;

    public CollectionPostController(BoardAccess access, CollectionItems items, CollectionDirectory collections) {
        this.access = access;
        this.items = items;
        this.collections = collections;
    }

    /** Puts the post in and tells who can read it there. */
    @PostMapping
    public String add(@RequestParam String board, @RequestParam Long id,
                      @AuthenticationPrincipal DatabaseUserPrincipal principal, RedirectAttributes flash) {
        var opened = access.open(board);
        try {
            flash.addFlashAttribute("collectionScope", items.add(principal.getUserId(), opened, id));
            collections.own(principal.getUserId()).ifPresent(collection -> {
                flash.addFlashAttribute("collectionPath", "/collections/" + collection.getPublicKey());
                flash.addFlashAttribute("collectionOpen", collection.isOpen());
            });
        } catch (BusinessException e) {
            flash.addFlashAttribute("collectionProblem", e.getMessage());
        }
        return back(opened.getCode(), id);
    }

    @PostMapping("/remove")
    public String remove(@RequestParam String board, @RequestParam Long id,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, RedirectAttributes flash) {
        var opened = access.open(board);
        items.remove(principal.getUserId(), id);
        flash.addFlashAttribute("collectionRemoved", true);
        return back(opened.getCode(), id);
    }

    private static String back(String code, Long id) {
        return "redirect:" + BoardPages.postPath(code, id) + "#collection-button";
    }
}
