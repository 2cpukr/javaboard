package com.javaboard.service.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Stream;

/**
 * Mails that cannot wait in the queue of {@link MailService}, which is in the database: what sending needs is read
 * beforehand ({@link #servers}), so a mail goes out while the database is down, or through the servers that were set
 * before someone changed them. Never throws; a failure is logged without the address.
 */
@Component
public class UrgentMail {

    private static final Logger log = LoggerFactory.getLogger(UrgentMail.class);

    /** The servers mails go through as they were when read. */
    public static final class Servers {

        public static final Servers NONE = new Servers(List.of());
        private final List<MailDispatch.Ready> servers;

        private Servers(List<MailDispatch.Ready> servers) {
            this.servers = servers;
        }

        /** Whether mail is set up. */
        public boolean any() {
            return !servers.isEmpty();
        }

        /** These, then those of {@code others} that are not among them. */
        public Servers then(Servers others) {
            return new Servers(Stream.concat(servers.stream(), others.servers.stream()).distinct().toList());
        }
    }

    /** Whether a mail server took the mail, and if not, why in plain words ({@link MailTestProblem}). */
    public record Result(boolean sent, String problem) {
    }

    private final MailDispatch dispatch;
    private final MailUsage usage;

    public UrgentMail(MailDispatch dispatch, MailUsage usage) {
        this.dispatch = dispatch;
        this.usage = usage;
    }

    /** What is set now. Call inside a read-only transaction. */
    public Servers servers() {
        return new Servers(dispatch.ready());
    }

    /** Sends and waits for the server. */
    public Result send(Servers servers, String to, String subject, String text) {
        return send(servers, to, subject, text, true);
    }

    /** {@link #send} without counting the mail in the service's daily limit, which the database keeps. */
    public Result sendWithoutDatabase(Servers servers, String to, String subject, String text) {
        return send(servers, to, subject, text, false);
    }

    private Result send(Servers servers, String to, String subject, String text, boolean count) {
        if (!servers.any()) {
            return new Result(false, MailAdminService.MAIL_NEEDED);
        }
        try {
            var used = dispatch.sendThrough(servers.servers, to, subject, text);
            if (count) {
                usage.sent(used.route().provider());
            }
            return new Result(true, null);
        } catch (RuntimeException e) {
            log.warn("Urgent mail not sent: {}", MailFailures.of(e).failure());
            return new Result(false, MailTestProblem.of(servers.servers.getFirst().route().provider(), e));
        }
    }
}
