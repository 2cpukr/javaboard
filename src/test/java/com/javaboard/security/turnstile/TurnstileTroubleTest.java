package com.javaboard.security.turnstile;

import com.javaboard.service.system.AdminAlerts;
import com.javaboard.support.FakeTurnstileServer;
import org.junit.jupiter.api.Test;

import java.net.URI;

import static com.javaboard.security.turnstile.TurnstileVerifier.Result.FAILED;
import static com.javaboard.security.turnstile.TurnstileVerifier.Result.PASSED;
import static com.javaboard.security.turnstile.TurnstileVerifier.Result.UNAVAILABLE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/** Administrators are told when the bot check cannot be asked: not of one slow answer, at once of a wrong key. */
class TurnstileTroubleTest {

    private final AdminAlerts alerts = mock(AdminAlerts.class);

    @Test
    void severalChecksInARowWithoutAnAnswerAreToldOnce() {
        var cloudflare = new FakeTurnstileServer("key");
        try {
            var verifier = new TurnstileVerifier(new TurnstileTrouble(alerts), URI.create(cloudflare.verifyUrl()));
            assertThat(verifier.verify("key", "down", null)).isEqualTo(UNAVAILABLE);
            assertThat(verifier.verify("key", "down", null)).isEqualTo(UNAVAILABLE);
            assertThat(verifier.verify("key", "good", null)).isEqualTo(PASSED);
            assertThat(verifier.verify("key", "down", null)).isEqualTo(UNAVAILABLE);
            assertThat(verifier.verify("key", "down", null)).isEqualTo(UNAVAILABLE);
            assertThat(verifier.verify("key", "bad", null)).isEqualTo(FAILED);
            verify(alerts, never()).raise(any(), any(), any(), any());

            for (int i = 0; i < 5; i++) {
                verifier.verify("key", "down", null);
            }
            verify(alerts, times(1)).raise(eq(TurnstileTrouble.KIND), eq("turnstile"), any(), contains("status 500"));
        } finally {
            cloudflare.stop();
        }
    }

    @Test
    void aRefusedSecretKeyIsToldAtOnce() {
        var trouble = new TurnstileTrouble(alerts);
        trouble.keyRefused("invalid-input-secret");
        trouble.keyRefused("invalid-input-secret");
        verify(alerts, times(1)).raise(eq(TurnstileTrouble.KIND), any(), any(), contains("비밀 키"));
    }
}
