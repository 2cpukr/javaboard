package com.javaboard.controller.minigame;

import com.javaboard.controller.FormErrors;
import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.minigame.SutdaForm;
import com.javaboard.dto.minigame.SutdaResult;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.minigame.MiniGamePlays;
import com.javaboard.service.minigame.MiniGameRankings;
import com.javaboard.service.minigame.sutda.SutdaGame;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.function.Supplier;

/**
 * The 섯다 page ({@code templates/games/sutda.html}): everyone sees the rules; a member bets, is sent back to the page
 * with their cards, and goes or folds, which sends them back with the result. The page's script turns the cards over.
 */
@SitePage
public class SutdaController {

    private static final String PAGE = "redirect:/games/sutda";

    private final SutdaGame game;
    private final MiniGameRankings rankings;

    public SutdaController(SutdaGame game, MiniGameRankings rankings) {
        this.game = game;
        this.rankings = rankings;
    }

    @GetMapping("/games/sutda")
    public String page(@AuthenticationPrincipal DatabaseUserPrincipal principal, Model model) {
        if (!game.enabled()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        var sutda = game.page(principal == null ? null : principal.getUserId());
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", new SutdaForm((long) sutda.minBet()));
        }
        model.addAttribute("sutda", sutda);
        if (principal != null) {
            model.addAttribute("gameRanking", rankings.view(SutdaGame.KEY));
        }
        return "games/sutda";
    }

    @PostMapping("/games/sutda")
    public String deal(@ModelAttribute("form") SutdaForm form, BindingResult result,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, Model model, RedirectAttributes redirect) {
        if (!result.hasErrors()) {
            try {
                game.deal(principal.getUserId(), form.getBet());
                redirect.addFlashAttribute("dealt", true);
                return PAGE;
            } catch (BusinessException e) {
                if (e.getStatus() == HttpStatus.NOT_FOUND) {
                    throw e;
                }
                FormErrors.reject(result, e);
            } catch (DataIntegrityViolationException e) {
                result.reject("busy", MiniGamePlays.BUSY);
            }
        }
        return page(principal, model);
    }

    @PostMapping("/games/sutda/go")
    public String go(@RequestParam(required = false) String round, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                     RedirectAttributes redirect) {
        return finish(redirect, () -> game.go(principal.getUserId(), round));
    }

    @PostMapping("/games/sutda/fold")
    public String fold(@RequestParam(required = false) String round, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                       RedirectAttributes redirect) {
        return finish(redirect, () -> game.fold(principal.getUserId(), round));
    }

    private String finish(RedirectAttributes redirect, Supplier<SutdaResult> choice) {
        try {
            var result = choice.get();
            redirect.addFlashAttribute("result", result);
            redirect.addFlashAttribute("form", new SutdaForm(result.stake()));
        } catch (BusinessException e) {
            if (e.getStatus() == HttpStatus.NOT_FOUND) {
                throw e;
            }
            redirect.addFlashAttribute("refused", e.getMessage());
        }
        return PAGE;
    }
}
