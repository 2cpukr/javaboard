package com.javaboard.controller.admin.popular;

import com.javaboard.controller.admin.AdminListPage;
import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.popular.PopularArticleAdminService;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** The popular post board: its posts newest first, by board and status, each removable (blocked) or put back. */
@AdminMenu(value = PopularArticleAdminService.MENU, label = "인기글", group = "게시판", order = 46,
        icon = "M11.48 3.499a.562.562 0 0 1 1.04 0l2.125 5.111a.563.563 0 0 0 .475.345l5.518.442c.499.04.701.663.321.988l-4.204 3.602a.563.563 0 0 0-.182.557l1.285 5.385a.562.562 0 0 1-.84.61l-4.725-2.885a.562.562 0 0 0-.586 0L6.982 20.54a.562.562 0 0 1-.84-.61l1.285-5.386a.562.562 0 0 0-.182-.557l-4.204-3.602a.562.562 0 0 1 .321-.988l5.518-.442a.563.563 0 0 0 .475-.345L11.48 3.5Z")
@AdminPage
public class PopularArticlePageController {

    private final PopularArticleAdminService service;

    public PopularArticlePageController(PopularArticleAdminService service) {
        this.service = service;
    }

    /** {@code board} and {@code status} filter; {@code page} is 1-based. */
    @GetMapping(value = "/admin/popular-articles", produces = MediaType.TEXT_HTML_VALUE)
    public String popularArticles(@RequestParam(required = false) Long board,
                                  @RequestParam(defaultValue = "ALL") PopularArticleAdminService.Status status,
                                  @RequestParam(defaultValue = "1") int page, Model model) {
        AdminListPage.show(model, "entries", page, number -> service.page(board, status, number));
        model.addAttribute("boards", service.boards());
        model.addAttribute("boardId", board);
        model.addAttribute("status", status);
        model.addAttribute("listUrl", "/admin/popular-articles?status=" + status + (board == null ? "" : "&board=" + board));
        return "admin/popular-articles";
    }
}
