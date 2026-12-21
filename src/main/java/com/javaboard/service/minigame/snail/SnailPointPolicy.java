package com.javaboard.service.minigame.snail;

import com.javaboard.service.point.policy.PointPolicySection;
import com.javaboard.service.point.policy.PointText;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** The snail race's points on the point policy page, while the game is on (the rules its page shows). */
@Component
public class SnailPointPolicy implements PointPolicySection {

    private final SnailSettings settings;

    public SnailPointPolicy(SnailSettings settings) {
        this.settings = settings;
    }

    @Override
    public int order() {
        return 40;
    }

    @Override
    public Optional<Section> section(Authentication viewer) {
        if (!settings.enabled()) {
            return Optional.empty();
        }
        var lines = new ArrayList<String>();
        lines.add("달팽이 " + settings.snails() + "마리 중 하나에 " + PointText.plain(settings.minBet()) + "~"
                + PointText.plain(settings.maxBet()) + "을 겁니다. 건 포인트는 바로 빠집니다.");
        lines.add("1등이면 건 포인트의 " + settings.firstTimes() + "배를 받습니다.");
        if (settings.secondTimes() > 0) {
            lines.add(settings.secondTimes() == 1 ? "2등이면 건 포인트를 그대로 돌려받습니다."
                    : "2등이면 건 포인트의 " + settings.secondTimes() + "배를 받습니다.");
        }
        if (settings.thirdPoints() > 0) {
            lines.add("3등이면 " + PointText.plain(settings.thirdPoints()) + "을 받습니다.");
        }
        lines.add("그 밖의 등수면 건 포인트를 잃습니다. 하루 " + settings.dailyPlays() + "판까지 할 수 있습니다."
                + " 받은 포인트는 회원 순위의 얻은 포인트에 들어가지 않습니다.");
        return Optional.of(new Section("minigame-snail", "미니 게임: 달팽이 경주", List.copyOf(lines), List.of(),
                settings.gamePage(), "달팽이 경주 하기"));
    }
}
