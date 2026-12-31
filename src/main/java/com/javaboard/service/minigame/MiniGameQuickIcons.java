package com.javaboard.service.minigame;

import com.javaboard.service.board.home.QuickIconSource;
import com.javaboard.service.board.home.QuickIcons.QuickIcon;
import org.springframework.stereotype.Component;

import java.util.List;

/** The mini games that are on among the icon shortcuts: one whose order is below 0 before 출석체크, the others after it. */
@Component
class MiniGameQuickIcons implements QuickIconSource {

    private final MiniGames games;

    MiniGameQuickIcons(MiniGames games) {
        this.games = games;
    }

    @Override
    public List<QuickIcon> quickIcons() {
        return games.enabled().stream().map(game -> new QuickIcon(game.key(), game.name(), game.path(), game.icon(),
                game.order() < 0 ? game.order() : game.order() + 1, true, false, game.inApp())).toList();
    }
}
