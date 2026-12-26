package com.javaboard.controller.board;

import com.javaboard.controller.FormErrors;
import com.javaboard.controller.site.SitePage;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.poll.PollResultVisibility;
import com.javaboard.dto.board.BoardSummary;
import com.javaboard.dto.poll.PollEditing;
import com.javaboard.dto.poll.PollForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.poll.PollQueryService;
import com.javaboard.service.poll.PollService;
import com.javaboard.service.poll.PollVoteService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.validation.SmartValidator;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

/**
 * A post's poll, for signed-in members only (SecurityConfig): its author makes and changes it on one form page
 * ({@code board/poll}, which the post shows in a window over itself), closes or deletes it from the post; members vote on the post. Every action goes back to the
 * post's poll with what happened ({@code pollMessage}) or why it was refused ({@code pollError}).
 */
@SitePage
public class PollController {

    private static final String FORM = "board/poll";

    private final BoardAccess access;
    private final PollService polls;
    private final PollQueryService query;
    private final PollVoteService votes;
    private final SmartValidator validator;

    public PollController(BoardAccess access, PollService polls, PollQueryService query, PollVoteService votes,
                          SmartValidator validator) {
        this.access = access;
        this.polls = polls;
        this.query = query;
        this.votes = votes;
        this.validator = validator;
    }

    @GetMapping("/boards/{code}/{id}/poll/new")
    public String newForm(@PathVariable String code, @PathVariable Long id,
                          @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication, Model model) {
        var board = readable(code, authentication);
        query.requireNew(board, id, principal.getUserId());
        return form(model, board, id, false, false, new PollForm());
    }

    @PostMapping("/boards/{code}/{id}/poll/new")
    public String create(@PathVariable String code, @PathVariable Long id, @Valid @ModelAttribute("form") PollForm form,
                         BindingResult result, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                         Authentication authentication, Model model, RedirectAttributes flash) {
        var board = readable(code, authentication);
        return save(result, model, board, id, false, false, form, flash, "투표를 만들었습니다.",
                () -> polls.create(board, id, principal.getUserId(), form));
    }

    /** The same sent from the window over the post (site-ui/form-window.js): where the poll is now, or why not. */
    @PostMapping(value = "/boards/{code}/{id}/poll/new", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<SentAnswer> createInPlace(@PathVariable String code, @PathVariable Long id,
                                                    @Valid @ModelAttribute("form") PollForm form, BindingResult result,
                                                    @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                                    Authentication authentication, HttpServletRequest request) {
        var board = readable(code, authentication);
        return answer(result, board, id, request, () -> polls.create(board, id, principal.getUserId(), form));
    }

    @GetMapping("/boards/{code}/{id}/poll/edit")
    public String editForm(@PathVariable String code, @PathVariable Long id,
                           @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication, Model model) {
        var board = readable(code, authentication);
        var editing = query.editing(board, id, principal.getUserId());
        return form(model, board, id, true, editing.locked(), editing.form());
    }

    @PostMapping("/boards/{code}/{id}/poll/edit")
    public String edit(@PathVariable String code, @PathVariable Long id, @ModelAttribute("form") PollForm form,
                       BindingResult result, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                       Authentication authentication, Model model, RedirectAttributes flash) {
        var board = readable(code, authentication);
        var editing = checkEdited(board, id, principal, form, result);
        return save(result, model, board, id, true, editing.locked(), form, flash,
                editing.locked() ? "투표 마감 일시를 바꿨습니다." : "투표를 수정했습니다.",
                () -> change(editing, board, id, principal, form));
    }

    @PostMapping(value = "/boards/{code}/{id}/poll/edit", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<SentAnswer> editInPlace(@PathVariable String code, @PathVariable Long id,
                                                  @ModelAttribute("form") PollForm form, BindingResult result,
                                                  @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                                  Authentication authentication, HttpServletRequest request) {
        var board = readable(code, authentication);
        var editing = checkEdited(board, id, principal, form, result);
        return answer(result, board, id, request, () -> change(editing, board, id, principal, form));
    }

    /**
     * Checks the changed form against the poll of now, which it returns: once members voted (locked) only the end may
     * change and the rest of the form is what is stored.
     */
    private PollEditing checkEdited(Board board, Long id, DatabaseUserPrincipal principal, PollForm form, BindingResult result) {
        var editing = query.editing(board, id, principal.getUserId());
        if (editing.locked()) {
            form.keepAllButEnd(editing.form());
        } else {
            validator.validate(form, result);
        }
        return editing;
    }

    private void change(PollEditing editing, Board board, Long id, DatabaseUserPrincipal principal, PollForm form) {
        editing.requireShownBy(form);
        polls.edit(board, id, principal.getUserId(), form);
    }

    private static ResponseEntity<SentAnswer> answer(BindingResult result, Board board, Long id,
                                                     HttpServletRequest request, Runnable change) {
        if (result.hasErrors()) {
            return ResponseEntity.badRequest().body(new SentAnswer(null, result.getAllErrors().getFirst().getDefaultMessage()));
        }
        return SentAnswer.of(() -> {
            try {
                change.run();
            } catch (DataIntegrityViolationException e) {
                throw alreadyThere();
            }
            return pollPath(board, id);
        }, request);
    }

    private static BusinessException alreadyThere() {
        return new BusinessException(HttpStatus.CONFLICT, "이 글에는 이미 투표가 있습니다.");
    }

    @PostMapping("/boards/{code}/{id}/poll/close")
    public String close(@PathVariable String code, @PathVariable Long id,
                        @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                        RedirectAttributes flash) {
        var board = readable(code, authentication);
        return act(board, id, flash, "투표를 마감했습니다.", () -> polls.close(board, id, principal.getUserId()));
    }

    @PostMapping("/boards/{code}/{id}/poll/delete")
    public String delete(@PathVariable String code, @PathVariable Long id,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                         RedirectAttributes flash) {
        var board = readable(code, authentication);
        return act(board, id, flash, "투표를 삭제했습니다.",
                () -> polls.delete(board, id, principal.getUserId(), access.permissions(authentication, board)));
    }

    @PostMapping("/boards/{code}/{id}/poll/vote")
    public String vote(@PathVariable String code, @PathVariable Long id,
                       @RequestParam(name = "option", required = false) List<Long> options,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                       RedirectAttributes flash) {
        var board = access.open(code);
        var permissions = access.permissions(authentication, board);
        try {
            flash.addFlashAttribute("pollMessage", votes.vote(board, id, principal.getUserId(), options, permissions));
        } catch (BusinessException e) {
            if (e.getStatus() == HttpStatus.NOT_FOUND || e.getStatus() == HttpStatus.FORBIDDEN) {
                throw e;
            }
            flash.addFlashAttribute("pollError", e.getMessage());
        } catch (DataIntegrityViolationException e) {
            // A double click raced its own first vote, which counted.
            flash.addFlashAttribute("pollError", PollVoteService.ALREADY_VOTED);
        }
        return backToPoll(board, id);
    }

    private Board readable(String code, Authentication authentication) {
        var board = access.open(code);
        BoardAccess.require(access.permissions(authentication, board).read(), "이 게시판의 글을 볼 권한이 없습니다.");
        return board;
    }

    /** Saves and goes back to the post, or shows the form again with what was entered and why it was refused. */
    private String save(BindingResult result, Model model, Board board, Long id, boolean editing, boolean locked,
                        PollForm form, RedirectAttributes flash, String done, Runnable change) {
        if (!result.hasErrors()) {
            try {
                change.run();
                flash.addFlashAttribute("pollMessage", done);
                return backToPoll(board, id);
            } catch (BusinessException e) {
                if (e.getStatus() != HttpStatus.CONFLICT) {
                    throw e;
                }
                FormErrors.reject(result, e);
            } catch (DataIntegrityViolationException e) {
                FormErrors.reject(result, alreadyThere());
            }
        }
        return form(model, board, id, editing, locked, form);
    }

    /** A button on the post: done, or refused with the reason (409); anything else is an error page. */
    private String act(Board board, Long id, RedirectAttributes flash, String done, Runnable change) {
        try {
            change.run();
            flash.addFlashAttribute("pollMessage", done);
        } catch (BusinessException e) {
            if (e.getStatus() != HttpStatus.CONFLICT) {
                throw e;
            }
            flash.addFlashAttribute("pollError", e.getMessage());
        }
        return backToPoll(board, id);
    }

    /** The form page; with {@code locked} only the end may change. */
    private String form(Model model, Board board, Long id, boolean editing, boolean locked, PollForm form) {
        model.addAttribute("board", BoardSummary.of(board));
        model.addAttribute("articleId", id);
        model.addAttribute("editing", editing);
        model.addAttribute("locked", locked);
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", form);
        }
        model.addAttribute("visibilities", PollResultVisibility.values());
        model.addAttribute("maxOptions", PollForm.MAX_OPTIONS);
        return FORM;
    }

    private static String backToPoll(Board board, Long id) {
        return "redirect:" + pollPath(board, id);
    }

    private static String pollPath(Board board, Long id) {
        return BoardPages.postPath(board.getCode(), id) + "#poll";
    }
}
