package com.javaboard.service.emergency;

import com.javaboard.service.member.MemberInfoViewLimit;
import com.javaboard.service.member.signin.SignInFailureWatch;
import com.javaboard.service.system.AdminAlertRaised;
import com.javaboard.security.turnstile.TurnstileTrouble;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * 보안 경고: many sign-ins failed in a short time over all addresses ({@link SignInFailureWatch}), the bot check
 * (Cloudflare Turnstile) cannot be asked ({@link TurnstileTrouble}), or an administrator asked to see more members than
 * allowed ({@link MemberInfoViewLimit}). Sent as the admin alert says it is news
 * ({@link AdminAlertRaised#tell}). Also what super administrators change ({@link SuperAdminChangeAlert}).
 */
@Component
public class SecurityAlert implements EmergencyAlertKind {

    public static final String ID = "SECURITY";
    private static final Set<String> ALERT_KINDS = Set.of(SignInFailureWatch.KIND, TurnstileTrouble.KIND,
            MemberInfoViewLimit.KIND);

    private final EmergencyAlerts alerts;

    public SecurityAlert(EmergencyAlerts alerts) {
        this.alerts = alerts;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String label() {
        return "보안 경고";
    }

    @Override
    public String description() {
        return "10분 동안 로그인 실패가 많을 때(여러 IP를 합쳐서), 봇 확인(Turnstile)을 할 수 없을 때, "
                + "관리자가 회원 정보 조회 한도를 넘었을 때, "
                + "최고 관리자만 바꿀 수 있는 설정이나 긴급 알림 받는 사람이 바뀌었을 때. " + AdminAlertRaised.REPEATS;
    }

    @Override
    public int order() {
        return 18;
    }

    @EventListener
    public void onRaised(AdminAlertRaised raised) {
        if (raised.tell() && ALERT_KINDS.contains(raised.kind())) {
            alerts.send(ID, raised.dedupeKey(), raised.title(), raised.message());
        }
    }
}
