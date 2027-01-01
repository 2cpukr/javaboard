package com.javaboard.service.mailrequest;

import com.javaboard.domain.maillog.MailRequestResult;
import com.javaboard.repository.maillog.MailRequestRepository;
import com.javaboard.service.mail.bounce.MailBouncedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/** Writes on the record of a requested mail that it came back: the latest one that went to the address, as services tell the address only. */
@Component
class MailRequestBounces {

    /** Mail servers give up after a few days at most. */
    private static final Duration LATEST = Duration.ofDays(7);

    private final MailRequestRepository requests;

    MailRequestBounces(MailRequestRepository requests) {
        this.requests = requests;
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onBounced(MailBouncedEvent event) {
        var now = Instant.now();
        requests.findLatest(MailRequests.emailHash(event.email()), MailRequestResult.SENT, now.minus(LATEST), Limit.of(1))
                .forEach(row -> requests.bounced(row.id(), row.createdAt(), MailRequestResult.BOUNCED, event.bounce().failure(),
                        MailRequests.domain(event.email()), now));
    }
}
