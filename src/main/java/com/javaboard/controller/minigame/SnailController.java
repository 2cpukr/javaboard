package com.javaboard.controller.minigame;

import com.javaboard.controller.FormErrors;
import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.minigame.SnailForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.minigame.MiniGamePlays;
import com.javaboard.service.minigame.MiniGameRankings;
import com.javaboard.service.minigame.snail.SnailGame;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * The snail race page ({@code templates/games/snail.html}): everyone sees the rules; a member bets on one snail and
 * is sent back to the page with the race's result, which the page's script shows running.
 */
@SitePage
public class SnailController {

    private final SnailGame game;
    private final MiniGameRankings rankings;

    public SnailController(SnailGame game, MiniGameRankings rankings) {
        this.game = game;
        this.rankings = rankings;
    }

    @GetMapping("/games/snail")
    public String page(@AuthenticationPrincipal DatabaseUserPrincipal principal, Model model) {
        if (!game.enabled()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        var snail = game.page(principal == null ? null : principal.getUserId());
        if (!model.containsAttribute("form")) {
            var form = new SnailForm();
            form.setBet((long) snail.minBet());
            model.addAttribute("form", form);
        }
        model.addAttribute("snail", snail);
        if (principal != null) {
            model.addAttribute("gameRanking", rankings.view(SnailGame.KEY));
        }
        return "games/snail";
    }

    @PostMapping("/games/snail")
    public String play(@ModelAttribute("form") SnailForm form, BindingResult result,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, Model model, RedirectAttributes redirect) {
        if (!result.hasErrors()) {
            try {
                redirect.addFlashAttribute("race", game.play(principal.getUserId(), form.getSnail(), form.getBet()));
                redirect.addFlashAttribute("form", form);
                return "redirect:/games/snail";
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
}
