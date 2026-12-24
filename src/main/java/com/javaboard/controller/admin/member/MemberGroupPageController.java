package com.javaboard.controller.admin.member;

import com.javaboard.security.menu.AdminMenu;
import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.service.member.MemberGroupAdminService;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@AdminMenu(value = "member-groups", label = "회원그룹 관리", group = "회원", order = 29,
        icon = "M9.568 3H5.25A2.25 2.25 0 0 0 3 5.25v4.318c0 .597.237 1.17.659 1.591l9.581 9.581c.699.699 1.78.872 2.607.33a18.095 18.095 0 0 0 5.223-5.223c.542-.827.369-1.908-.33-2.607L11.16 3.66A2.25 2.25 0 0 0 9.568 3Z|M6 6h.008v.008H6V6Z")
@AdminPage
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
public class MemberGroupPageController {

    private final MemberGroupAdminService service;

    public MemberGroupPageController(MemberGroupAdminService service) {
        this.service = service;
    }

    @GetMapping(value = "/admin/member-groups", produces = MediaType.TEXT_HTML_VALUE)
    public String memberGroups(Model model) {
        model.addAttribute("groups", service.findAll());
        return "admin/member-groups";
    }
}
