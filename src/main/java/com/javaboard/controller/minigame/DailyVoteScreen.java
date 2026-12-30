package com.javaboard.controller.minigame;

import com.javaboard.dto.minigame.vote.DailyVoteForm;
import com.javaboard.dto.minigame.vote.DailyVotePage;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.minigame.vote.DailyVoteQueryService;
import com.javaboard.service.minigame.vote.DailyVoteWaits;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** The daily vote's page ({@code games/vote}) as its controllers show it: as it is, or with the form of what is being changed in place. */
@Component
class DailyVoteScreen {

    private final DailyVoteQueryService query;
    private final DailyVoteWaits waits;
    private final DailyVoteAdministrators administrators;

    DailyVoteScreen(DailyVoteQueryService query, DailyVoteWaits waits, DailyVoteAdministrators administrators) {
        this.query = query;
        this.waits = waits;
        this.administrators = administrators;
    }

    /** {@code form} in the model: what was typed. */
    String show(DailyVoteBack at, Authentication authentication, DatabaseUserPrincipal principal, Model model) {
        var view = query.view(principal == null ? null : principal.getUserId(), administrators.are(authentication), at.number(), at.onMissed(), at.morePast());
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", new DailyVoteForm());
        }
        if (principal != null && !at.onMissed()) {
            waits.candidate(principal.getUserId()).ifPresent(wait -> model.addAttribute("candidateWait", wait));
        }
        model.addAttribute("vote", view.page());
        model.addAttribute("nav", view.nav());
        return "games/vote";
    }

    /** Back to the page without the form when what is changed is no longer where the reader saw it. */
    String edit(DailyVotePage.Editing editing, DailyVoteBack at, Authentication authentication, DatabaseUserPrincipal principal,
                Model model, RedirectAttributes redirect) {
        var name = show(at, authentication, principal, model);
        if (!((DailyVotePage) model.getAttribute("vote")).shows(editing)) {
            return DailyVoteController.act(at, redirect, () -> "그사이 목록이 바뀌었습니다. 다시 눌러 주세요.");
        }
        model.addAttribute("editing", editing);
        return name;
    }
}
