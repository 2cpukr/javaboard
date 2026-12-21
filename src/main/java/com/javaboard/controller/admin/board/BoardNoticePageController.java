package com.javaboard.controller.admin.board;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.board.notice.ArticleNoticeAdminService;
import com.javaboard.service.board.BoardAdminService;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

/** A board's notices (the 공지 button on 게시판 관리): its list with a notice switch on each first post. */
@AdminMenu(BoardAdminService.MENU)
@AdminPage
public class BoardNoticePageController {

    private final ArticleNoticeAdminService notices;

    public BoardNoticePageController(ArticleNoticeAdminService notices) {
        this.notices = notices;
    }

    @GetMapping(value = "/admin/boards/{id}/notices", produces = MediaType.TEXT_HTML_VALUE)
    public String notices(@PathVariable Long id, @RequestParam(defaultValue = "1") int page,
                          @RequestParam(required = false) ArticleSearch.Field field, @RequestParam(required = false) String q,
                          Model model) {
        var view = notices.page(id, page, new ArticleSearch(field, q));
        model.addAttribute("board", view.board());
        model.addAttribute("list", view.list());
        model.addAttribute("siteNotices", view.siteNotices());
        model.addAttribute("base", "/admin/boards/" + id + "/notices");
        return "admin/board-notices";
    }
}
