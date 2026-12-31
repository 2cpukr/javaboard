package com.javaboard.service.board.home;

import com.javaboard.service.attendance.AttendanceSettings;
import com.javaboard.service.minigame.MiniGame;
import com.javaboard.service.minigame.MiniGames;
import com.javaboard.service.ranking.RankingSettings;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * The icon shortcuts over the sidebar's menu (fragments/quick-icons), in order: the mini games whose order is below 0
 * (A vs B), 출석체크, the other mini games and 회원순위, each while it is on. A member gathers them with the boards in 내 게시판
 * ({@link com.javaboard.service.board.MyBoards}). Settings kept in memory, so they need no query. Templates: {@code @quickIcons.shown()}.
 */
@Component("quickIcons")
public class QuickIcons {

    private final AttendanceSettings attendance;
    private final RankingSettings ranking;
    private final MiniGames games;

    public QuickIcons(AttendanceSettings attendance, RankingSettings ranking, MiniGames games) {
        this.attendance = attendance;
        this.ranking = ranking;
        this.games = games;
    }

    /**
     * @param key    letters that stay the same, as kept in 내 게시판 and sent to the app; never a number
     * @param icon   its picture as a fragment expression ({@link MiniGame#icon})
     * @param game   whether it is a mini game
     * @param signIn whether it only leads a visitor to the sign-in page
     * @param inApp  whether the app has it too
     */
    public record QuickIcon(String key, String name, String path, String icon, boolean game, boolean signIn, boolean inApp) {
    }

    public List<QuickIcon> shown() {
        var icons = new ArrayList<QuickIcon>();
        var on = games.enabled();
        on.stream().filter(game -> game.order() < 0).map(QuickIcons::of).forEach(icons::add);
        if (attendance.enabled()) {
            icons.add(new QuickIcon("attendance", "출석체크", "/attendance", "fragments/quick-icons :: calendar", false, false, true));
        }
        on.stream().filter(game -> game.order() >= 0).map(QuickIcons::of).forEach(icons::add);
        if (ranking.enabled()) {
            icons.add(new QuickIcon("ranking", "회원순위", "/rankings", "fragments/quick-icons :: trophy", false, true, true));
        }
        return icons;
    }

    private static QuickIcon of(MiniGame game) {
        return new QuickIcon(game.key(), game.name(), game.path(), game.icon(), true, false, game.inApp());
    }
}
