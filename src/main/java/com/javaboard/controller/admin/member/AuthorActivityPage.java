package com.javaboard.controller.admin.member;

import com.javaboard.service.board.AuthorActivityService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

/**
 * Fills {@code admin/member-activity.html} for one member's posts or comments: the same page opens from 회원 관리 and
 * from 신고 관리 (each under its own menu permission), with {@code base} the page's own address, {@code menu} the
 * sidebar entry and {@code back} the list it came from.
 */
@Component
public class AuthorActivityPage {

    private final AuthorActivityService service;

    public AuthorActivityPage(AuthorActivityService service) {
        this.service = service;
    }

    public String show(Model model, Authentication viewer, Long userId, String kind, Long board, int page,
                       String base, String menu, String back, String backLabel) {
        var found = service.find(viewer, userId, AuthorActivityService.Kind.of(kind), board, page);
        model.addAttribute("author", found);
        model.addAttribute("kinds", AuthorActivityService.Kind.values());
        model.addAttribute("base", base);
        model.addAttribute("menu", menu);
        model.addAttribute("back", back);
        model.addAttribute("backLabel", backLabel);
        return "admin/member-activity";
    }
}
