package com.javaboard.security.turnstile;

import com.javaboard.service.block.BotBlockAdminService;
import com.javaboard.service.system.AdminAlertLink;
import com.javaboard.service.system.AdminAlertLinkSource;
import com.javaboard.service.system.AdminAlerts;
import com.javaboard.service.system.BlockAlertSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * Raises the admin alert {@value #KIND} when Cloudflare cannot say whether visitors are people: at once when it refuses
 * the site's secret key, after {@value #IN_A_ROW} checks in a row without an answer otherwise (one slow answer is not
 * an outage). At most once per {@link #GAP} on this server. Meanwhile some places let visitors in unchecked and the
 * others turn them away ({@link TurnstileGate}), which nobody would tell the administrators.
 */
@Component
public class TurnstileTrouble implements AdminAlertLinkSource, BlockAlertSource {

    public static final String KIND = "TURNSTILE_DOWN";
    static final int IN_A_ROW = 3;
    static final Duration GAP = Duration.ofMinutes(10);

    private final AdminAlerts alerts;
    private final Clock clock;
    private int unanswered;
    private Instant raisedAt = Instant.EPOCH;

    @Autowired
    public TurnstileTrouble(AdminAlerts alerts) {
        this(alerts, Clock.systemUTC());
    }

    TurnstileTrouble(AdminAlerts alerts, Clock clock) {
        this.alerts = alerts;
        this.clock = clock;
    }

    /** Cloudflare answered about a visitor. */
    public synchronized void answered() {
        unanswered = 0;
    }

    /** The site's secret key is refused: no visitor can pass until it is corrected. */
    public void keyRefused(String code) {
        if (due(true)) {
            raise("Cloudflare가 이 사이트의 비밀 키를 받지 않습니다(" + code + "). 사이트 설정의 Turnstile 키를 확인하세요.");
        }
    }

    /** Cloudflare could not be asked, or did not answer. */
    public void noAnswer(String reason) {
        if (due(false)) {
            raise("Cloudflare가 " + IN_A_ROW + "번 넘게 이어서 답하지 않습니다(" + reason
                    + "). 서버에서 바깥으로 나가는 연결과 Cloudflare 상태를 확인하세요.");
        }
    }

    private synchronized boolean due(boolean atOnce) {
        unanswered++;
        var now = clock.instant();
        if (!atOnce && unanswered < IN_A_ROW || raisedAt.plus(GAP).isAfter(now)) {
            return false;
        }
        raisedAt = now;
        return true;
    }

    private void raise(String message) {
        alerts.raise(KIND, "turnstile", "봇 확인(Turnstile)을 할 수 없음", message
                + " 그동안 '확인이 안 될 때 통과'로 정한 곳은 확인 없이 지나가고, 나머지는 막힙니다.");
    }

    @Override
    public List<AdminAlertLink> adminAlertLinks() {
        return List.of(new AdminAlertLink(KIND, BotBlockAdminService.MENU, "/admin/bot-block", "봇 차단 보기"));
    }

    @Override
    public Set<String> blockAlertKinds() {
        return Set.of(KIND);
    }
}
