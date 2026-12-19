package com.javaboard.controller.member;

import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Without mail set up the recovery pages do not exist and the sidebar marks them as not ready. */
class AccountRecoveryOffTest extends WebIntegrationTest {

    @Test
    void recoveryWaitsForMail() throws Exception {
        for (var path : new String[]{"/find-id", "/find-password", "/reset-password?token=x"}) {
            assertThat(get(browser(), path).statusCode()).as(path).isEqualTo(404);
        }
        assertThat(get(browser(), "/").body()).doesNotContain("(준비 중)").doesNotContain("href=\"/find-id\"");
        assertThat(get(browser(), "/login").body()).doesNotContain("href=\"/find-id\"");
    }
}
