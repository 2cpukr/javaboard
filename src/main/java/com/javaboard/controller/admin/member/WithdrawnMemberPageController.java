package com.javaboard.controller.admin.member;

import com.javaboard.security.menu.AdminMenu;
import com.javaboard.controller.admin.AdminListPage;
import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.service.member.MemberQueryService;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@AdminMenu(value = "withdrawn-members", label = "탈퇴 회원", group = "회원", order = 35,
        icon = "M22 10.5h-6m-2.25-4.125a3.375 3.375 0 1 1-6.75 0 3.375 3.375 0 0 1 6.75 0ZM4 19.235v-.11a6.375 6.375 0 0 1 12.75 0v.109A12.318 12.318 0 0 1 10.374 21c-2.331 0-4.512-.645-6.374-1.766Z")
@AdminPage
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
public class WithdrawnMemberPageController {

    private final MemberQueryService service;

    public WithdrawnMemberPageController(MemberQueryService service) {
        this.service = service;
    }

    /** Lists withdrawn members, newest sign-up first, paged by {@code admin.page_size}. {@code page} is 1-based. */
    @GetMapping(value = "/admin/withdrawn-members", produces = MediaType.TEXT_HTML_VALUE)
    public String withdrawnMembers(@RequestParam(defaultValue = "1") int page,
                                   @RequestParam(required = false) Long older, @RequestParam(required = false) Long newer,
                                   Model model) {
        AdminListPage.show(model, "members", service.findWithdrawnPage(page, older, newer));
        return "admin/withdrawn-members";
    }
}
