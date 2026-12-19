package com.javaboard.controller.admin.poll;

import com.javaboard.controller.admin.AdminListPage;
import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.poll.PollAdminService;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 투표 모아 보기: the polls of the boards the administrator looks after (every board for a top administrator), by
 * board and state, and one poll's results (counts only).
 */
@AdminMenu(value = PollAdminService.MENU, label = "투표 모아 보기", group = "게시판", order = 47,
        icon = "M3 13.125C3 12.504 3.504 12 4.125 12h2.25c.621 0 1.125.504 1.125 1.125v6.75C7.5 20.496 6.996 21 6.375 21h-2.25A1.125 1.125 0 0 1 3 19.875v-6.75ZM9.75 8.625c0-.621.504-1.125 1.125-1.125h2.25c.621 0 1.125.504 1.125 1.125v11.25c0 .621-.504 1.125-1.125 1.125h-2.25a1.125 1.125 0 0 1-1.125-1.125V8.625ZM16.5 4.125c0-.621.504-1.125 1.125-1.125h2.25C20.496 3 21 3.504 21 4.125v15.75c0 .621-.504 1.125-1.125 1.125h-2.25a1.125 1.125 0 0 1-1.125-1.125V4.125Z")
@AdminPage
public class PollAdminPageController {

    private final PollAdminService polls;

    public PollAdminPageController(PollAdminService polls) {
        this.polls = polls;
    }

    @GetMapping(value = "/admin/polls", produces = MediaType.TEXT_HTML_VALUE)
    public String list(@RequestParam(required = false) Long board,
                       @RequestParam(defaultValue = "ALL") PollAdminService.State state,
                       @RequestParam(defaultValue = "1") int page, Model model) {
        AdminListPage.show(model, "entries", page, number -> polls.page(board, state, number));
        model.addAttribute("boards", polls.boards());
        model.addAttribute("boardId", board);
        model.addAttribute("state", state);
        model.addAttribute("states", PollAdminService.State.values());
        model.addAttribute("listUrl", "/admin/polls?state=" + state + (board == null ? "" : "&board=" + board));
        return "admin/polls";
    }

    @GetMapping(value = "/admin/polls/{id}", produces = MediaType.TEXT_HTML_VALUE)
    public String results(@PathVariable Long id, Model model) {
        model.addAttribute("results", polls.results(id));
        return "admin/poll";
    }
}
