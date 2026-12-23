package com.javaboard.service.mail;

import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;
import org.eclipse.angus.mail.smtp.SMTPAddressFailedException;
import org.eclipse.angus.mail.smtp.SMTPSendFailedException;
import org.eclipse.angus.mail.smtp.SMTPSenderFailedException;
import org.eclipse.angus.mail.util.MailConnectException;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import com.javaboard.domain.mail.MailFailure;

import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.ArrayDeque;
import java.util.HashSet;

import static com.javaboard.domain.mail.MailFailure.CONNECT;
import static com.javaboard.domain.mail.MailFailure.LOGIN;
import static com.javaboard.domain.mail.MailFailure.OTHER;
import static com.javaboard.domain.mail.MailFailure.RECIPIENT;
import static com.javaboard.domain.mail.MailFailure.REJECTED;
import static com.javaboard.domain.mail.MailFailure.SENDER;

/** Reads a {@link MailFailure} and the SMTP reply code from the exception a send threw. */
public final class MailFailures {

    private MailFailures() {
    }

    /** What failed and the SMTP reply code if the server gave one. */
    public record Cause(MailFailure failure, Integer replyCode) {
    }

    /** Reads the exception a send threw (Spring's {@code MailException} and what it wraps). */
    public static Cause of(Throwable thrown) {
        var seen = new HashSet<Throwable>();
        var queue = new ArrayDeque<Throwable>();
        queue.add(thrown);
        Cause rejected = null;
        while (!queue.isEmpty()) {
            var next = queue.poll();
            if (!seen.add(next)) {
                continue;
            }
            var cause = direct(next);
            if (cause != null && cause.failure() != REJECTED) {
                return cause;
            }
            if (cause != null && rejected == null) {
                rejected = cause;
            }
            more(next, queue);
        }
        return rejected != null ? rejected : new Cause(OTHER, null);
    }

    private static Cause direct(Throwable thrown) {
        return switch (thrown) {
            case MailAuthenticationException e -> new Cause(LOGIN, null);
            case AuthenticationFailedException e -> new Cause(LOGIN, null);
            case MailConnectException e -> new Cause(CONNECT, null);
            case ConnectException e -> new Cause(CONNECT, null);
            case UnknownHostException e -> new Cause(CONNECT, null);
            case NoRouteToHostException e -> new Cause(CONNECT, null);
            case SocketTimeoutException e -> new Cause(CONNECT, null);
            case SMTPSenderFailedException e -> new Cause(SENDER, code(e.getReturnCode()));
            case SMTPAddressFailedException e -> new Cause(RECIPIENT, code(e.getReturnCode()));
            case SMTPSendFailedException e -> new Cause(REJECTED, code(e.getReturnCode()));
            case SendFailedException e when e.getInvalidAddresses() != null && e.getInvalidAddresses().length > 0 ->
                    new Cause(RECIPIENT, null);
            default -> null;
        };
    }

    private static void more(Throwable thrown, ArrayDeque<Throwable> queue) {
        if (thrown.getCause() != null) {
            queue.add(thrown.getCause());
        }
        if (thrown instanceof MailSendException send) {
            queue.addAll(send.getFailedMessages().values());
            for (var each : send.getMessageExceptions()) {
                queue.add(each);
            }
        }
        if (thrown instanceof MessagingException messaging && messaging.getNextException() != null) {
            queue.add(messaging.getNextException());
        }
    }

    private static Integer code(int replyCode) {
        return replyCode > 0 ? replyCode : null;
    }
}
