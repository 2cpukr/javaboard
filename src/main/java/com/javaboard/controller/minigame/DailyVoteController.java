package com.javaboard.controller.minigame;

import com.javaboard.controller.FormErrors;
import com.javaboard.controller.site.SitePage;
import com.javaboard.domain.minigame.vote.VoteChoice;
import com.javaboard.dto.minigame.vote.DailyVoteForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.service.minigame.MiniGamePlays;
import com.javaboard.service.minigame.vote.DailyVoteCandidates;
import com.javaboard.service.minigame.vote.DailyVoteMarks;
import com.javaboard.service.minigame.vote.DailyVoteQueryService;
import com.javaboard.service.minigame.vote.DailyVoting;
import com.javaboard.service.report.BoardReportQueryService;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.function.Supplier;

/**
 * The daily vote page ({@code templates/games/vote.html}): everyone sees today's two choices, the coming candidates and
 * past votes; members vote, put up candidates, recommend and report them. Every action leads back to the page, which
 * says what was done, or why not, in a toast ({@code voteNotice}).
 */
@SitePage
public class DailyVoteController {

    private static final String BACK = "redirect:/games/vote";

    private final DailyVoteQueryService query;
    private final DailyVoting voting;
    private final DailyVoteCandidates candidates;
    private final DailyVoteMarks marks;
    private final AdminMenuAccess menus;

    public DailyVoteController(DailyVoteQueryService query, DailyVoting voting, DailyVoteCandidates candidates,
                               DailyVoteMarks marks, AdminMenuAccess menus) {
        this.query = query;
        this.voting = voting;
        this.candidates = candidates;
        this.marks = marks;
        this.menus = menus;
    }

    @GetMapping("/games/vote")
    public String page(@RequestParam(defaultValue = "1") int page, @RequestParam(required = false) String past,
                       Authentication authentication, @AuthenticationPrincipal DatabaseUserPrincipal principal, Model model) {
        var view = query.view(principal == null ? null : principal.getUserId(), administers(authentication), page, past != null);
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", new DailyVoteForm());
        }
        model.addAttribute("vote", view.page());
        model.addAttribute("nav", view.nav());
        return "games/vote";
    }

    @PostMapping("/games/vote")
    public String vote(@RequestParam Long vote, @RequestParam VoteChoice choice, @RequestParam(defaultValue = "1") int page,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, RedirectAttributes redirect) {
        return act(page, redirect, () -> {
            voting.vote(principal.getUserId(), vote, choice);
            return null;
        });
    }

    @PostMapping("/games/vote/candidates")
    public String add(@Valid @ModelAttribute("form") DailyVoteForm form, BindingResult result,
                      Authentication authentication, @AuthenticationPrincipal DatabaseUserPrincipal principal, Model model,
                      RedirectAttributes redirect) {
        if (!result.hasErrors()) {
            try {
                candidates.add(principal.getUserId(), form.getChoiceA(), form.getChoiceB());
                redirect.addFlashAttribute("voteNotice", "후보를 올렸습니다.");
                return BACK;
            } catch (BusinessException e) {
                if (e.getStatus() == HttpStatus.NOT_FOUND) {
                    throw e;
                }
                FormErrors.reject(result, e);
            }
        }
        return page(1, null, authentication, principal, model);
    }

    /** {@code on}: true recommends, false takes it back, so a second press sent twice changes nothing. */
    @PostMapping("/games/vote/candidates/{id}/recommend")
    public String recommend(@PathVariable Long id, @RequestParam boolean on, @RequestParam(defaultValue = "1") int page,
                            @AuthenticationPrincipal DatabaseUserPrincipal principal, RedirectAttributes redirect) {
        return act(page, redirect, () -> {
            marks.recommend(principal.getUserId(), id, on);
            return null;
        });
    }

    @PostMapping("/games/vote/candidates/{id}/report")
    public String report(@PathVariable Long id, @RequestParam(defaultValue = "1") int page, Authentication authentication,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, RedirectAttributes redirect) {
        boolean administrator = administers(authentication);
        return act(page, redirect, () -> marks.report(principal.getUserId(), id, administrator)
                ? "후보를 내렸습니다." : "신고했습니다.");
    }

    @PostMapping("/games/vote/candidates/{id}/delete")
    public String delete(@PathVariable Long id, @RequestParam(defaultValue = "1") int page,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, RedirectAttributes redirect) {
        return act(page, redirect, () -> {
            candidates.deleteOwn(principal.getUserId(), id);
            return "후보를 지웠습니다.";
        });
    }

    /** An administrator who handles reports takes a candidate down at once, for free. */
    private boolean administers(Authentication authentication) {
        return menus.can(authentication, BoardReportQueryService.MENU, AclPermission.MANAGE);
    }

    /** Something done on the page: back to it with what to say (null: the page shows it), also why it was refused. */
    private static String act(int page, RedirectAttributes redirect, Supplier<String> action) {
        String notice;
        try {
            notice = action.get();
        } catch (BusinessException e) {
            if (e.getStatus() == HttpStatus.NOT_FOUND) {
                throw e;
            }
            notice = e.getMessage();
        } catch (DataIntegrityViolationException e) {
            notice = MiniGamePlays.BUSY;
        }
        if (notice != null) {
            redirect.addFlashAttribute("voteNotice", notice);
        }
        if (page > 1) {
            redirect.addAttribute("page", page);
        }
        return BACK;
    }
}
