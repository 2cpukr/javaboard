package com.javaboard.service.point.policy;

import com.javaboard.service.partition.LogRetention;
import com.javaboard.service.point.PointRetention;
import com.javaboard.service.point.PointSettings;
import com.javaboard.service.settings.PeriodText;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The everyday points (signing in, sending messages) and how long points last, from {@link PointSettings} and the
 * point history's retention ({@link PointRetention}).
 */
@Component
public class EverydayPointPolicy implements PointPolicySection {

    private final PointSettings settings;
    private final LogRetention retention;

    public EverydayPointPolicy(PointSettings settings, LogRetention retention) {
        this.settings = settings;
        this.retention = retention;
    }

    @Override
    public int order() {
        return 10;
    }

    @Override
    public Optional<Section> section(Authentication viewer) {
        var lines = new ArrayList<String>();
        int login = settings.login();
        if (login > 0) {
            lines.add("하루 한 번 로그인하면 " + PointText.plain(login) + "을 받습니다.");
        } else if (login < 0) {
            lines.add("하루 한 번 로그인할 때 " + PointText.plain(-login) + "을 씁니다.");
        }
        int message = settings.messageSend();
        if (message > 0 && settings.messageDailyLimit() > 0) {
            lines.add("쪽지를 보내면 받는 사람마다 " + PointText.plain(message) + "을 받습니다(하루 "
                    + settings.messageDailyLimit() + "통까지, 나에게 보낸 쪽지는 제외).");
        } else if (message < 0) {
            lines.add("쪽지를 보낼 때 받는 사람마다 " + PointText.plain(-message) + "을 씁니다. 포인트가 모자라면 보낼 수 없습니다.");
        }
        var expiry = settings.expiry();
        if (!expiry.isZero()) {
            lines.add("받은 포인트는 " + PeriodText.text(expiry) + "이 지나면 사라집니다. 쓸 때는 먼저 사라질 포인트부터 씁니다.");
        }
        var kept = PeriodText.months(retention.months(PointRetention.KEY));
        lines.add("포인트 내역은 " + kept + " 동안 보관합니다. 받은 달에서 " + kept
                + "이 지난 다음 달 15일에 그때 남은 포인트도 함께 사라집니다.");
        lines.add("관리자가 이벤트 등으로 포인트를 주거나 뺄 수 있고, 그때는 알림으로 알려 드립니다.");
        return Optional.of(new Section("everyday", "기본", List.copyOf(lines), List.of(), "/my/points", "내 포인트 보기"));
    }
}
