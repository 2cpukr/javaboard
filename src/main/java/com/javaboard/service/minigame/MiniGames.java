package com.javaboard.service.minigame;

import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;

/** All mini games ({@link MiniGame} beans) and the ones turned on. */
@Component
public class MiniGames {

    private final List<MiniGame> games;

    public MiniGames(List<MiniGame> games) {
        this.games = games.stream().sorted(Comparator.comparingInt(MiniGame::order)).toList();
    }

    /** The games turned on, in order. */
    public List<MiniGame> enabled() {
        return games.stream().filter(MiniGame::enabled).toList();
    }

    /** The games turned on that the app has as well ({@link MiniGame#inApp}), in order. */
    public List<MiniGame> enabledInApp() {
        return games.stream().filter(game -> game.inApp() && game.enabled()).toList();
    }
}
