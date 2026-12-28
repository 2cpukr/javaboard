package com.javaboard.service.minigame.sutda;

import com.javaboard.service.point.policy.PointPolicySection;
import com.javaboard.service.point.policy.PointText;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/** The points of 섯다 on the point policy page, while the game is on (the rules its page shows). */
@Component
public class SutdaPointPolicy implements PointPolicySection {

    private final SutdaSettings settings;

    public SutdaPointPolicy(SutdaSettings settings) {
        this.settings = settings;
    }

    @Override
    public int order() {
        return 41;
    }

    @Override
    public Optional<Section> section(Authentication viewer) {
        if (!settings.enabled()) {
            return Optional.empty();
        }
        var lines = List.of(
                "화투 두 장을 받을 때 " + PointText.plain(settings.minBet()) + "~" + PointText.plain(settings.maxBet())
                        + "을 겁니다. 입력한 포인트는 바로 빠집니다.",
                "\"가기\"를 고르면 같은 포인트를 한 번 더 걸고 컴퓨터와 겨룹니다. 이기면 건 포인트를 모두 더한 것의 "
                        + settings.winTimes().toPlainString() + "배를 받고, 비기면 그대로 돌려받고, 지면 잃습니다.",
                "\"죽기\"를 고르면 처음 건 포인트만 잃습니다. 다음 날까지 고르지 않은 판은 죽은 것으로 칩니다.",
                "1점이 안 되는 끝자리는 버립니다. 하루 " + settings.dailyPlays() + "판까지 할 수 있습니다."
                        + " 받은 포인트는 회원순위의 얻은 포인트에 들어가지 않습니다.");
        return Optional.of(new Section("minigame-sutda", "미니 게임: 섯다", lines, List.of(), settings.gamePage(), "섯다 하기"));
    }
}
