package com.javaboard.controller.minigame;

import com.javaboard.controller.FormErrors;
import com.javaboard.controller.site.SitePage;
import com.javaboard.domain.minigame.vote.VoteChoice;
import com.javaboard.dto.minigame.vote.DailyVoteForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.minigame.MiniGamePlays;
import com.javaboard.service.minigame.vote.DailyVoteCandidates;
import com.javaboard.service.minigame.vote.DailyVoteDesk;
import com.javaboard.service.minigame.vote.DailyVoteMarks;
import com.javaboard.service.minigame.vote.DailyVoteQueryService;
import com.javaboard.service.minigame.vote.DailyVoteWaits;
import com.javaboard.service.minigame.vote.DailyVoting;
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

    private static final DailyVoteBack TOP = new DailyVoteBack(1, false, null);

    private final DailyVoteQueryService query;
    private final DailyVoting voting;
    private final DailyVoteCandidates candidates;
    private final DailyVoteWaits waits;
    private final DailyVoteMarks marks;
    private final DailyVoteDesk desk;
    private final DailyVoteAdministrators administrators;

    public DailyVoteController(DailyVoteQueryService query, DailyVoting voting, DailyVoteCandidates candidates,
                               DailyVoteWaits waits, DailyVoteMarks marks, DailyVoteDesk desk,
                               DailyVoteAdministrators administrators) {
        this.query = query;
        this.voting = voting;
        this.candidates = candidates;
        this.waits = waits;
        this.marks = marks;
        this.desk = desk;
        this.administrators = administrators;
    }

    @GetMapping("/games/vote")
    public String page(DailyVoteBack at, Authentication authentication, @AuthenticationPrincipal DatabaseUserPrincipal principal, Model model) {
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

    @PostMapping("/games/vote")
    public String vote(@RequestParam Long vote, @RequestParam VoteChoice choice, DailyVoteBack at,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, RedirectAttributes redirect) {
        return act(at, redirect, () -> {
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
                candidates.add(principal.getUserId(), form.getChoiceA(), form.getChoiceB(), form.photos());
                redirect.addFlashAttribute("voteNotice", "후보를 올렸습니다.");
                return BACK;
            } catch (BusinessException e) {
                if (e.getStatus() == HttpStatus.NOT_FOUND) {
                    throw e;
                }
                FormErrors.reject(result, e);
            }
        }
        return page(TOP, authentication, principal, model);
    }

    /** The page with the member's own candidate in its form, to be changed. */
    @GetMapping("/games/vote/candidates/{id}/edit")
    public String editForm(@PathVariable Long id, Authentication authentication,
                           @AuthenticationPrincipal DatabaseUserPrincipal principal, Model model, RedirectAttributes redirect) {
        try {
            var candidate = candidates.toEdit(principal.getUserId(), id);
            var form = new DailyVoteForm();
            form.setChoiceA(candidate.getChoiceA());
            form.setChoiceB(candidate.getChoiceB());
            model.addAttribute("form", form);
        } catch (BusinessException e) {
            return act(TOP, redirect, () -> {
                throw e;
            });
        }
        return editPage(id, authentication, principal, model);
    }

    private String editPage(Long id, Authentication authentication, DatabaseUserPrincipal principal, Model model) {
        model.addAttribute("editing", id);
        model.addAttribute("editingPhotos", query.photosOf(id));
        return page(TOP, authentication, principal, model);
    }

    @PostMapping("/games/vote/candidates/{id}/edit")
    public String edit(@PathVariable Long id, @Valid @ModelAttribute("form") DailyVoteForm form, BindingResult result,
                       Authentication authentication, @AuthenticationPrincipal DatabaseUserPrincipal principal, Model model,
                       RedirectAttributes redirect) {
        if (!result.hasErrors()) {
            try {
                candidates.edit(principal.getUserId(), id, form.getChoiceA(), form.getChoiceB(), form.photos());
                redirect.addFlashAttribute("voteNotice", "후보를 고쳤습니다.");
                return BACK;
            } catch (BusinessException e) {
                if (e.getStatus() == HttpStatus.NOT_FOUND) {
                    throw e;
                }
                FormErrors.reject(result, e);
            }
        }
        return editPage(id, authentication, principal, model);
    }

    /** {@code on}: true recommends, false takes it back, so a second press sent twice changes nothing. */
    @PostMapping("/games/vote/candidates/{id}/recommend")
    public String recommend(@PathVariable Long id, @RequestParam boolean on, @RequestParam(defaultValue = "0") int seen,
                            DailyVoteBack at,
                            @AuthenticationPrincipal DatabaseUserPrincipal principal, RedirectAttributes redirect) {
        return act(at, redirect, () -> {
            marks.recommend(principal.getUserId(), id, on, seen);
            return null;
        });
    }

    @PostMapping("/games/vote/candidates/{id}/report")
    public String report(@PathVariable Long id, @RequestParam(defaultValue = "0") int seen, DailyVoteBack at, Authentication authentication,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, RedirectAttributes redirect) {
        return act(at, redirect, () -> {
            if (administrators.are(authentication)) {
                desk.takeDown(principal.getUserId(), id);
                return "후보를 내렸습니다.";
            }
            marks.report(principal.getUserId(), id, seen);
            return "신고했습니다.";
        });
    }

    /** An administrator closes one as secret. */
    @PostMapping("/games/vote/candidates/{id}/close")
    public String close(@PathVariable Long id, DailyVoteBack at, Authentication authentication,
                        @AuthenticationPrincipal DatabaseUserPrincipal principal, RedirectAttributes redirect) {
        administrators.require(authentication);
        return act(at, redirect, () -> {
            desk.close(principal.getUserId(), id);
            return "비밀로 닫았습니다.";
        });
    }

    @PostMapping("/games/vote/candidates/{id}/open")
    public String open(@PathVariable Long id, DailyVoteBack at, Authentication authentication,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, RedirectAttributes redirect) {
        administrators.require(authentication);
        return act(at, redirect, () -> {
            desk.open(principal.getUserId(), id);
            return "다시 열었습니다.";
        });
    }

    @PostMapping("/games/vote/candidates/{id}/delete")
    public String delete(@PathVariable Long id, DailyVoteBack at,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, RedirectAttributes redirect) {
        return act(at, redirect, () -> {
            candidates.deleteOwn(principal.getUserId(), id);
            return "후보를 지웠습니다.";
        });
    }

    /** Something done on the page: back to it with what to say (null: the page shows it), also why it was refused. */
    static String act(DailyVoteBack at, RedirectAttributes redirect, Supplier<String> action) {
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
        at.addTo(redirect);
        return BACK;
    }
}
