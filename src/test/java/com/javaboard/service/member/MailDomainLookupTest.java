package com.javaboard.service.member;

import com.javaboard.service.member.MailDomainLookup.Answer;
import com.javaboard.support.FakeDns;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeout;

/** What the DNS says about an email domain, and that an error or silence says nothing. */
class MailDomainLookupTest {

    @ParameterizedTest
    @CsvSource({"mx.test,TAKES_MAIL", "address.test,TAKES_MAIL", "address6.test,TAKES_MAIL", "nomail.test,NO_MAIL",
            "nothing.test,NO_MAIL", "missing.test,NO_MAIL", "broken.test,UNKNOWN", "silent.test,UNKNOWN"})
    void theDomainTakesMailOrNotOrIsUnknown(String domain, Answer expected) {
        try (var dns = new FakeDns()) {
            var answer = assertTimeout(Duration.ofSeconds(3), () -> new MailDomainLookup(dns.url(), 300).ask(domain));
            assertThat(answer).isEqualTo(expected);
        }
    }

    @Test
    void noNameServerSaysNothing() {
        var dns = new FakeDns();
        dns.close();
        assertThat(new MailDomainLookup(dns.url(), 300).ask("mx.test")).isEqualTo(Answer.UNKNOWN);
    }
}
