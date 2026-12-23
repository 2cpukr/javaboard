package com.javaboard.service.member.signin;

import com.javaboard.service.modulelog.ModuleLogRouter;
import com.javaboard.domain.audit.AuditAction;
import com.javaboard.repository.audit.SecurityAuditLogRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.system.AdminAlerts;
import com.javaboard.service.system.OperationsAlertSettings;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/** Failed sign-ins from many addresses, each below its own limit, are told once per ten minutes, naming nobody. */
class SignInFailureWatchTest extends WebIntegrationTest {

    @Autowired
    private SecurityAuditLogRepository logs;
    @Autowired
    private AuditRecorder audit;
    @Autowired
    private OperationsAlertSettings settings;

    private final AdminAlerts alerts = mock(AdminAlerts.class);

    @AfterEach
    void clean() {
        jdbcTemplate.update("DELETE FROM security_audit_logs");
    }

    @Test
    void manyFailuresOverAllAddressesAreToldOncePerWindow() {
        jdbcTemplate.update("DELETE FROM security_audit_logs");
        siteSettings().set(OperationsAlertSettings.SIGN_IN_FAILURES_KEY, 5);
        var watch = new SignInFailureWatch(logs, alerts, settings, mock(ModuleLogRouter.class));
        for (int i = 1; i <= 4; i++) {
            fail(AuditAction.LOGIN_FAILURE, i);
        }
        fail(AuditAction.ACCESS_DENIED, 9);
        var now = Instant.now().plusSeconds(1);
        watch.check(now);
        verifyNoInteractions(alerts);

        fail(AuditAction.LOGIN_FAILURE, 5);
        watch.check(now.plusSeconds(1));
        watch.check(now.plusSeconds(60));
        verify(alerts, times(1)).raise(eq(SignInFailureWatch.KIND), any(), eq("로그인 실패 급증"),
                argThat(message -> message.contains("로그인이 5번 실패") && !message.contains("198.51.100")));
    }

    @Test
    void zeroTurnsItOffAndOldFailuresDoNotCount() {
        siteSettings().set(OperationsAlertSettings.SIGN_IN_FAILURES_KEY, 0);
        fail(AuditAction.LOGIN_FAILURE, 1);
        var watch = new SignInFailureWatch(logs, alerts, settings, mock(ModuleLogRouter.class));
        watch.check(Instant.now().plusSeconds(1));
        siteSettings().set(OperationsAlertSettings.SIGN_IN_FAILURES_KEY, 1);
        watch.check(Instant.now().plus(SignInFailureWatch.WINDOW).plusSeconds(5));
        verifyNoInteractions(alerts);
        assertThat(settings.signInFailures()).isEqualTo(1);
    }

    private void fail(AuditAction action, int address) {
        audit.recordSecurityFailure(action, "/login", "BAD_CREDENTIALS", "198.51.100." + address, "test", null);
    }
}
