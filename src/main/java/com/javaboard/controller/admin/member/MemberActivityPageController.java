package com.javaboard.controller.admin.member;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.security.menu.AdminMenu;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

/** A member's posts or comments on the whole site, from the member list ("글·댓글"). */
@AdminMenu("members")
@AdminPage
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
public class MemberActivityPageController {

    private final AuthorActivityPage page;

    public MemberActivityPageController(AuthorActivityPage page) {
        this.page = page;
    }

    /** {@code type} is {@code articles} (default) or {@code comments}, {@code board} one board, {@code page} 1-based. */
    @GetMapping(value = "/admin/members/{id}/activity", produces = MediaType.TEXT_HTML_VALUE)
    public String activity(@PathVariable Long id, @RequestParam(required = false) String type,
                           @RequestParam(required = false) Long board, @RequestParam(defaultValue = "1") int page,
                           Authentication authentication, Model model) {
        return this.page.show(model, authentication, id, type, board, page, "/admin/members/" + id + "/activity",
                "members", "/admin/members", "회원 관리");
    }
}
