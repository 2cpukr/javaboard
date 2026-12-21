package com.javaboard.service.point.gift;

import com.javaboard.service.point.policy.PointPolicySection;
import com.javaboard.service.point.policy.PointText;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** The point policy's part on gifting points to another member, while gifting is on ({@link PointGiftSettings}). */
@Component
public class GiftPointPolicy implements PointPolicySection {

    private final PointGiftSettings settings;

    public GiftPointPolicy(PointGiftSettings settings) {
        this.settings = settings;
    }

    @Override
    public int order() {
        return 15;
    }

    @Override
    public Optional<Section> section(Authentication viewer) {
        if (!settings.open()) {
            return Optional.empty();
        }
        var rules = settings.rules();
        var lines = new ArrayList<String>();
        lines.add("내 포인트를 다른 회원에게 한 번에 " + PointText.plain(rules.min()) + "~" + PointText.plain(rules.max())
                + " 선물할 수 있습니다(레벨 " + rules.minLevel() + " 이상). 받는 회원에게 바로 들어가고 되돌릴 수 없습니다.");
        if (rules.feePercent() > 0) {
            lines.add("보내는 회원이 선물한 포인트의 " + rules.feePercent() + "%를 수수료로 더 냅니다.");
        }
        if (rules.limitCount() > 0) {
            lines.add("선물은 " + rules.limitText() + "까지 보낼 수 있습니다.");
        }
        lines.add("메시지를 쓰면 쪽지로 함께 보내며, 쪽지 규칙과 비용이 그대로 적용됩니다. 서로 차단한 회원에게는 보낼 수 없습니다.");
        lines.add("선물받은 포인트는 받은 날부터 유효기간을 새로 셉니다. 회원 순위의 얻은 포인트에는 들어가지 않습니다.");
        return Optional.of(new Section("gift", "포인트 선물하기", List.copyOf(lines), List.of(), "/my/points/gift",
                "포인트 선물하기"));
    }
}
