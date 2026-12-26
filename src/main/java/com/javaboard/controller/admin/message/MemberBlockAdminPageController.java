package com.javaboard.controller.admin.message;

import com.javaboard.controller.admin.AdminListPage;
import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.message.MemberBlockAdminService;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

/** 회원끼리 차단: members by how many members blocked them, and one member's blocks with the reasons given. */
@AdminMenu(value = MemberBlockAdminService.MENU, label = "회원끼리 차단", group = "회원", order = 33,
        icon = "M18.364 18.364A9 9 0 0 0 5.636 5.636m12.728 12.728A9 9 0 0 1 5.636 5.636m12.728 12.728L5.636 5.636")
@AdminPage
public class MemberBlockAdminPageController {

    private final MemberBlockAdminService blocks;

    public MemberBlockAdminPageController(MemberBlockAdminService blocks) {
        this.blocks = blocks;
    }

    @GetMapping(value = "/admin/member-blocks", produces = MediaType.TEXT_HTML_VALUE)
    public String list(@RequestParam(defaultValue = "1") int page, Model model) {
        AdminListPage.show(model, "entries", page, blocks::page);
        model.addAttribute("listUrl", "/admin/member-blocks");
        return "admin/member-blocks";
    }

    @GetMapping(value = "/admin/member-blocks/{userId}", produces = MediaType.TEXT_HTML_VALUE)
    public String member(@PathVariable Long userId, @RequestParam(defaultValue = "1") int page, Model model) {
        AdminListPage.show(model, "entries", page, number -> blocks.entries(userId, number));
        model.addAttribute("memberName", blocks.name(userId));
        model.addAttribute("memberId", userId);
        model.addAttribute("listUrl", "/admin/member-blocks/" + userId);
        return "admin/member-block";
    }
}
