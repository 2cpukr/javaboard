package com.javaboard.service.mail;

import com.javaboard.domain.mail.MailFailure;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import org.eclipse.angus.mail.smtp.SMTPAddressFailedException;
import org.eclipse.angus.mail.smtp.SMTPSendFailedException;
import org.eclipse.angus.mail.smtp.SMTPSenderFailedException;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;

import java.net.ConnectException;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** What a failed send is recorded as: the kind of failure and the SMTP reply code, read through Spring's wrapping. */
class MailFailuresTest {

    private static final InternetAddress ADDRESS = address();

    private static InternetAddress address() {
        try {
            return new InternetAddress("someone@example.test");
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** As {@code JavaMailSenderImpl} wraps a failed message. */
    private static MailSendException wrapped(Exception cause) {
        return new MailSendException(Map.of(new Object(), cause));
    }

    @Test
    void theServersAnswerTellsWhatFailed() {
        assertThat(MailFailures.of(new MailAuthenticationException(new AuthenticationFailedException("535"))))
                .isEqualTo(new MailFailures.Cause(MailFailure.LOGIN, null));
        assertThat(MailFailures.of(new org.springframework.mail.MailSendException("Mail server connection failed",
                new MessagingException("Couldn't connect", new ConnectException("refused")))))
                .isEqualTo(new MailFailures.Cause(MailFailure.CONNECT, null));
        var recipient = new SMTPAddressFailedException(ADDRESS, "RCPT TO", 550, "550 5.1.1 no such user someone@example.test");
        var send = new SMTPSendFailedException("RCPT TO", 550, "550 refused", new MessagingException("x", recipient),
                null, null, new jakarta.mail.Address[]{ADDRESS});
        assertThat(MailFailures.of(wrapped(send))).as("the recipient's refusal inside the send's")
                .isEqualTo(new MailFailures.Cause(MailFailure.RECIPIENT, 550));
        assertThat(MailFailures.of(wrapped(new SMTPSenderFailedException(ADDRESS, "MAIL FROM", 553, "553 not yours"))))
                .isEqualTo(new MailFailures.Cause(MailFailure.SENDER, 553));
        assertThat(MailFailures.of(wrapped(new SMTPSendFailedException("DATA", 554, "554 spam", null, null, null, null))))
                .as("refused without saying more").isEqualTo(new MailFailures.Cause(MailFailure.REJECTED, 554));
        assertThat(MailFailures.of(new MailSendException("Couldn't connect to host")))
                .isEqualTo(new MailFailures.Cause(MailFailure.OTHER, null));
    }
}
