package com.javaboard.controller.board;

import com.javaboard.controller.FormErrors;
import com.javaboard.controller.site.SitePage;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.BoardSummary;
import com.javaboard.dto.giveaway.GiveawayForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.giveaway.GiveawayEntryService;
import com.javaboard.service.giveaway.GiveawayService;
import com.javaboard.service.giveaway.GiveawaySettings;
import com.javaboard.service.point.PointSettings;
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
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.function.Supplier;

/**
 * A post's giveaway (나눔 신청), for signed-in members only (SecurityConfig): its author makes it on a form page
 * ({@code board/giveaway}) and calls it off from the post; members apply and withdraw on the post. Every action goes
 * back to the post's giveaway with what happened ({@code giveawayMessage}) or why it was refused ({@code giveawayError}).
 */
@SitePage
public class GiveawayController {

    private static final String FORM = "board/giveaway";

    private final BoardAccess access;
    private final GiveawayService giveaways;
    private final GiveawayEntryService entries;
    private final PointSettings points;
    private final GiveawaySettings settings;

    public GiveawayController(BoardAccess access, GiveawayService giveaways, GiveawayEntryService entries,
                              PointSettings points, GiveawaySettings settings) {
        this.access = access;
        this.giveaways = giveaways;
        this.entries = entries;
        this.points = points;
        this.settings = settings;
    }

    @GetMapping("/boards/{code}/{id}/giveaway/new")
    public String newForm(@PathVariable String code, @PathVariable Long id,
                          @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication, Model model) {
        var board = readable(code, authentication);
        giveaways.requireNew(board, id, principal.getUserId());
        return form(model, board, id, new GiveawayForm());
    }

    @PostMapping("/boards/{code}/{id}/giveaway/new")
    public String create(@PathVariable String code, @PathVariable Long id,
                         @Valid @ModelAttribute("form") GiveawayForm form, BindingResult result,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                         Model model, RedirectAttributes flash) {
        var board = readable(code, authentication);
        if (!result.hasErrors()) {
            try {
                giveaways.create(board, id, principal.getUserId(), form);
                flash.addFlashAttribute("giveawayMessage", "나눔을 만들었습니다.");
                return back(board, id);
            } catch (BusinessException e) {
                if (e.getStatus() != HttpStatus.CONFLICT) {
                    throw e;
                }
                FormErrors.reject(result, e);
            } catch (DataIntegrityViolationException e) {
                FormErrors.reject(result, new BusinessException(HttpStatus.CONFLICT, "이 글에는 이미 나눔이 있습니다."));
            }
        }
        return form(model, board, id, form);
    }

    @PostMapping("/boards/{code}/{id}/giveaway/apply")
    public String apply(@PathVariable String code, @PathVariable Long id,
                        @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                        RedirectAttributes flash) {
        var board = access.open(code);
        return act(board, id, flash, () -> {
            try {
                return entries.apply(board, id, principal.getUserId(), access.permissions(authentication, board));
            } catch (DataIntegrityViolationException e) {
                // A double click raced its own first application, which counted.
                throw new BusinessException(HttpStatus.CONFLICT, GiveawayEntryService.ALREADY_APPLIED);
            }
        });
    }

    @PostMapping("/boards/{code}/{id}/giveaway/withdraw")
    public String withdraw(@PathVariable String code, @PathVariable Long id,
                           @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                           RedirectAttributes flash) {
        var board = access.open(code);
        return act(board, id, flash,
                () -> entries.withdraw(board, id, principal.getUserId(), access.permissions(authentication, board)));
    }

    @PostMapping("/boards/{code}/{id}/giveaway/cancel")
    public String cancel(@PathVariable String code, @PathVariable Long id,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                         RedirectAttributes flash) {
        var board = readable(code, authentication);
        return act(board, id, flash, () -> {
            giveaways.cancel(board, id, principal.getUserId());
            return "나눔을 취소했습니다.";
        });
    }

    private Board readable(String code, Authentication authentication) {
        var board = access.open(code);
        BoardAccess.require(access.permissions(authentication, board).read(), "이 게시판의 글을 볼 권한이 없습니다.");
        return board;
    }

    /** A button on the post: done, or refused with the reason (409); anything else is an error page. */
    private String act(Board board, Long id, RedirectAttributes flash, Supplier<String> change) {
        try {
            flash.addFlashAttribute("giveawayMessage", change.get());
        } catch (BusinessException e) {
            if (e.getStatus() != HttpStatus.CONFLICT) {
                throw e;
            }
            flash.addFlashAttribute("giveawayError", e.getMessage());
        }
        return back(board, id);
    }

    private String form(Model model, Board board, Long id, GiveawayForm form) {
        model.addAttribute("board", BoardSummary.of(board));
        model.addAttribute("articleId", id);
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", form);
        }
        model.addAttribute("maxWinners", GiveawayForm.MAX_WINNERS);
        model.addAttribute("pointsOn", points.enabled());
        model.addAttribute("feePercent", settings.feePercent());
        model.addAttribute("maxCost", settings.maxCost());
        return FORM;
    }

    private static String back(Board board, Long id) {
        return "redirect:" + BoardPages.postPath(board.getCode(), id) + "#giveaway";
    }
}
