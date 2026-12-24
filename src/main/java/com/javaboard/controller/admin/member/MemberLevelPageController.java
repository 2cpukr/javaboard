package com.javaboard.controller.admin.member;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.member.MemberLevelChange.Kind;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.member.level.MemberLevelAdminService;
import com.javaboard.service.member.level.MemberLevelUndoService;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@AdminMenu(value = MemberLevelPageController.MENU, label = "회원 레벨", group = "회원", order = 34,
        icon = "M3 13.125C3 12.504 3.504 12 4.125 12h2.25c.621 0 1.125.504 1.125 1.125v6.75C7.5 20.496 6.996 21 6.375 21h-2.25A1.125 1.125 0 0 1 3 19.875v-6.75ZM9.75 8.625c0-.621.504-1.125 1.125-1.125h2.25c.621 0 1.125.504 1.125 1.125v11.25c0 .621-.504 1.125-1.125 1.125h-2.25a1.125 1.125 0 0 1-1.125-1.125V8.625ZM16.5 4.125c0-.621.504-1.125 1.125-1.125h2.25C20.496 3 21 3.504 21 4.125v15.75c0 .621-.504 1.125-1.125 1.125h-2.25a1.125 1.125 0 0 1-1.125-1.125V4.125Z")
@AdminPage
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
public class MemberLevelPageController {

    public static final String MENU = "member-levels";

    private final MemberLevelAdminService service;
    private final MemberLevelUndoService undo;

    public MemberLevelPageController(MemberLevelAdminService service, MemberLevelUndoService undo) {
        this.undo = undo;
        this.service = service;
    }

    @GetMapping(value = "/admin/member-levels", produces = MediaType.TEXT_HTML_VALUE)
    public String levels(Model model) {
        model.addAttribute("levels", service.list());
        model.addAttribute("lastChange", undo.latest(Kind.HIGHEST));
        return "admin/member-levels";
    }
}
