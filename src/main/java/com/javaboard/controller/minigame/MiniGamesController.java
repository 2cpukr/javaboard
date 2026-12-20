package com.javaboard.controller.minigame;

import com.javaboard.security.SitePublicPages;
import java.util.List;
import com.javaboard.controller.site.SitePage;
import com.javaboard.service.minigame.MiniGames;
import org.springframework.http.HttpStatus;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.server.ResponseStatusException;

/** The games page ({@code templates/games.html}): the mini games turned on; 404 when none is. */
@SitePage
public class MiniGamesController implements SitePublicPages {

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

    /** Mini games: everyone sees the pages, members play (MiniGamesController, SnailController). */
    @Override
    public List<String> paths() {
        return List.of("/games", "/games/*");
    }
}
