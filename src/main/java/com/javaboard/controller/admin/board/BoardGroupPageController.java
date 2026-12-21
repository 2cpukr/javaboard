package com.javaboard.controller.admin.board;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.board.BoardGroupAdminService;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@AdminMenu(value = BoardGroupAdminService.MENU, label = "게시판 그룹", group = "게시판", order = 40,
        icon = "M6 6.878V6a2.25 2.25 0 0 1 2.25-2.25h7.5A2.25 2.25 0 0 1 18 6v.878m-12 0c.235-.083.487-.128.75-.128h10.5c.263 0 .515.045.75.128m-12 0A2.25 2.25 0 0 0 4.5 9v.878m13.5-3A2.25 2.25 0 0 1 19.5 9v.878m0 0a2.246 2.246 0 0 0-.75-.128H5.25c-.263 0-.515.045-.75.128m15 0A2.25 2.25 0 0 1 21 12v6a2.25 2.25 0 0 1-2.25 2.25H5.25A2.25 2.25 0 0 1 3 18v-6c0-.98.626-1.813 1.5-2.122")
@AdminPage
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
public class BoardGroupPageController {

    private final BoardGroupAdminService service;

    public BoardGroupPageController(BoardGroupAdminService service) {
        this.service = service;
    }

    @GetMapping(value = "/admin/board-groups", produces = MediaType.TEXT_HTML_VALUE)
    public String boardGroups(Model model) {
        model.addAttribute("groups", service.findAll());
        model.addAttribute("boardsByGroup", service.boardsByGroup());
        return "admin/board-groups";
    }
}
