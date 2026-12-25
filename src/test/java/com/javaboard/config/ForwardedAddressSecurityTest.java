package com.javaboard.config;

import com.javaboard.repository.audit.SecurityAuditLogRepository;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.assertThat;

/** Security: a site without the prod profile (a test server behind nginx) knows its visitors with nothing set. */
class ForwardedAddressSecurityTest extends WebIntegrationTest {

    @Autowired private SecurityAuditLogRepository audits;

    @Test
    void theProxyOnThisComputerSaysWhereAVisitorComesFrom() throws Exception {
        assertThat(recorded("198.51.100.23")).isEqualTo("198.51.100.23");
        assertThat(recorded(null)).as("no proxy").isEqualTo("127.0.0.1");
    }

    /** nginx adds the address it sees to what the visitor sent: only its own, the last one, counts. */
    @Test
    void aComputerOnTheInternalNetworkCannotMakeUpAnAddress() throws Exception {
        assertThat(recorded("203.0.113.7, 192.168.1.50")).isEqualTo("192.168.1.50");
    }

    private String recorded(String forwardedFor) throws Exception {
        var request = htmlRequest("/api/v1/me");
        if (forwardedFor != null) {
            request.header("X-Forwarded-For", forwardedFor);
        }
        send(request);
        return audits.findAll(Sort.by(Sort.Direction.DESC, "id")).getFirst().getIpAddress();
    }
}
