package com.javaboard.service.minigame.snail;

import com.javaboard.dto.minigame.SnailPay;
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
                + PointText.plain(settings.maxBet()) + "을 겁니다. 입력한 포인트는 바로 빠집니다.");
        for (var pay : SnailPay.of(settings.firstTimes(), settings.secondTimes(), settings.thirdTimes())) {
            lines.add(pay.place() + "등이면 입력한 포인트" + (pay.even() ? "를 그대로 돌려받습니다."
                    : "의 " + pay.times().toPlainString() + "배를 " + (pay.part() ? "돌려받습니다." : "받습니다.")));
        }
        lines.add("그 밖의 등수면 입력한 포인트를 잃습니다. 1점이 안 되는 끝자리는 버립니다. 하루 " + settings.dailyPlays() + "판까지 할 수 있습니다."
                + " 받은 포인트는 회원순위의 얻은 포인트에 들어가지 않습니다.");
        return Optional.of(new Section("minigame-snail", "미니 게임: 달팽이 경주", List.copyOf(lines), List.of(),
                settings.gamePage(), "달팽이 경주 하기"));
    }
}
