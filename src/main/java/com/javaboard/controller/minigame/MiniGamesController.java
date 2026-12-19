package com.javaboard.controller.minigame;

import com.javaboard.controller.site.SitePage;
import com.javaboard.service.minigame.MiniGames;
import org.springframework.http.HttpStatus;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.server.ResponseStatusException;

/** The games page ({@code templates/games.html}): the mini games turned on; 404 when none is. */
@SitePage
public class MiniGamesController {

    private final MiniGames games;

    public MiniGamesController(MiniGames games) {
        this.games = games;
    }

    @GetMapping("/games")
    public String games(Model model) {
        var enabled = games.enabled();
        if (enabled.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        model.addAttribute("games", enabled);
        return "games";
    }
}
