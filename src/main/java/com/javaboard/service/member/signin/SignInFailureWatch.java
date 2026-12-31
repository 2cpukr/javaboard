package com.javaboard.service.member.signin;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.repository.audit.SecurityAuditLogRepository;
import com.javaboard.service.modulelog.ModuleLogRouter;
import com.javaboard.service.system.AdminAlertLink;
import com.javaboard.service.system.AdminAlertLinkSource;
import com.javaboard.service.system.AdminAlerts;
import com.javaboard.service.system.BlockAlertSource;
import com.javaboard.service.system.JobLabel;
import com.javaboard.service.system.OperationsAlertSettings;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * Raises the admin alert {@value #KIND} when at least the site setting
 * {@value OperationsAlertSettings#SIGN_IN_FAILURES_KEY} (100; 0: off) sign-ins failed within {@link #WINDOW}, all
 * addresses and accounts together. The limits per address and per account ({@code LoginAttemptLimiter}) do not see an
 * attack that uses each address a few times. Counts the security log once a minute, raising at most once per window;
 * no address or account is in the alert.
 */
@Component
public class SignInFailureWatch implements AdminAlertLinkSource, BlockAlertSource {

    public static final String KIND = "SIGN_IN_FAILURES";
    static final Duration WINDOW = Duration.ofMinutes(10);

    private final SecurityAuditLogRepository logs;
    private final AdminAlerts alerts;
    private final OperationsAlertSettings settings;
    private final ModuleLogRouter modules;
    private Instant raisedAt = Instant.EPOCH;

    public SignInFailureWatch(SecurityAuditLogRepository logs, AdminAlerts alerts, OperationsAlertSettings settings,
                              ModuleLogRouter modules) {
        this.modules = modules;
        this.logs = logs;
        this.alerts = alerts;
        this.settings = settings;
    }

    @JobLabel("로그인 실패 급증 확인")
    @Scheduled(fixedDelayString = "${javaboard.monitor.sign-in-interval:1m}",
            initialDelayString = "${javaboard.monitor.sign-in-interval:1m}")
    public void scheduledCheck() {
        check(Instant.now());
    }

    /** Counts the failures of the window before {@code now}. */
    public synchronized void check(Instant now) {
        int limit = settings.signInFailures();
        if (limit == 0 || raisedAt.plus(WINDOW).isAfter(now)) {
            return;
        }
        long failures = logs.countByActionAndCreatedAtGreaterThanEqual(AuditAction.LOGIN_FAILURE.name(), now.minus(WINDOW))
                + modules.signInFailuresSince(now.minus(WINDOW));
        if (failures < limit) {
            return;
        }
        raisedAt = now;
        alerts.raise(KIND, "sign-in", "로그인 실패 급증", "최근 " + WINDOW.toMinutes() + "분 동안 로그인이 " + failures
                + "번 실패했습니다(기준 " + limit + "번). 여러 IP로 비밀번호를 알아내려는 것일 수 있습니다. '보안 로그'에서 IP와 계정을 "
                + "확인하고, 필요하면 IP 차단이나 로그인 화면의 봇 확인(Turnstile)을 켜세요.");
    }

    @Override
    public List<AdminAlertLink> adminAlertLinks() {
        return List.of(new AdminAlertLink(KIND, "security-logs", "/admin/security-logs?outcome=failure&hours=24", "보안 로그 보기"));
    }

    @Override
    public Set<String> blockAlertKinds() {
        return Set.of(KIND);
    }
}
