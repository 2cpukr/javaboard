package com.javaboard.controller.app.site;

import com.javaboard.dto.app.AppMiniGameView;
import com.javaboard.dto.minigame.SnailPage;
import com.javaboard.dto.minigame.SnailResult;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.minigame.MiniGamePlays;
import com.javaboard.service.minigame.MiniGames;
import com.javaboard.service.minigame.snail.SnailGame;
import com.javaboard.service.request.RequestKeys;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * The mini games in the app, as on the web ({@code /games}, SnailController): the same games, rules, daily rounds and
 * points. Everyone reads the list and the rules; playing needs a signed-in member.
 */
@RestController
@Tag(name = "App - Mini games", description = "회원 앱: 미니 게임")
public class AppMiniGameController {

    /** Reads open to visitors (see SecurityConfig). */
    public static final String[] READ_PATHS = {"/api/v1/games", "/api/v1/games/*"};

    private final MiniGames games;
    private final SnailGame snail;
    private final RequestKeys once;

    public AppMiniGameController(MiniGames games, SnailGame snail, RequestKeys once) {
        this.once = once;
        this.games = games;
        this.snail = snail;
    }

    /** A bet: the snail's number (1 first) and the points. */
    public record SnailBet(Integer snail, Long bet) {
    }

    @GetMapping(value = "/api/v1/games", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "미니 게임 목록", description = "관리자가 켠 게임(웹 /games와 같은 순서, 웹에만 있는 섯다는 빠짐). 없으면 빈 목록. "
            + "앱은 화면이 있는 게임(key)만 보여 줍니다")
    public List<AppMiniGameView> games() {
        return games.enabledInApp().stream().map(game -> new AppMiniGameView(game.key(), game.name(), game.summary())).toList();
    }

    @GetMapping(value = "/api/v1/games/snail", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "달팽이 경주 규칙", description = "달팽이 수, 걸 수 있는 포인트, 1·2·3등 배수(소수 첫째 자리까지), 하루 판 수, "
            + "포인트가 켜져 있는지(pointsOn), 오늘 남은 판(left, 로그인 안 했으면 null). 게임이 꺼져 있으면 404")
    public SnailPage snail(@AuthenticationPrincipal DatabaseUserPrincipal principal) {
        if (!snail.enabled()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, SnailGame.OFF);
        }
        return snail.page(principal == null ? null : principal.getUserId());
    }

    @PostMapping(value = "/api/v1/games/snail", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "달팽이 경주 하기", description = "{snail, bet}: 서버가 순위를 정하고 포인트를 걸고 받는 것까지 한 번에 합니다. "
            + "응답 pick, bet, order(1등부터 달팽이 번호), place, payout, balance(남은 포인트), left(오늘 남은 판). "
            + "꺼져 있으면 404, 포인트가 꺼졌거나 오늘 판을 다 했으면 409, 달팽이·포인트가 범위 밖이면 400, 포인트가 모자라면 403." + RequestKeys.DOCS)
    public SnailResult playSnail(@RequestBody SnailBet bet,
                                 @RequestHeader(name = RequestKeys.HEADER, required = false) String key,
                                 @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        try {
            return once.once(principal.getUserId(), key, "snail", SnailResult.class,
                    () -> snail.play(principal.getUserId(), bet.snail(), bet.bet()));
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(HttpStatus.CONFLICT, MiniGamePlays.BUSY);
        }
    }
}
