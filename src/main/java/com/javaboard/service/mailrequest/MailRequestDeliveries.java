package com.javaboard.service.mailrequest;

import com.javaboard.domain.mail.MailFailure;
import com.javaboard.domain.maillog.MailRequestResult;
import com.javaboard.repository.maillog.MailRequestRepository;
import com.javaboard.service.mail.MailDeliveryListener;
import com.javaboard.service.mail.MailTrack;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/** Writes what became of a requested mail on its record as the mail queue sends it. */
@Component
class MailRequestDeliveries implements MailDeliveryListener {

    private final MailRequestRepository requests;

    MailRequestDeliveries(MailRequestRepository requests) {
        this.requests = requests;
    }

    @Override
    @Transactional
    public void sent(MailTrack track) {
        requests.sent(track.id(), at(track), MailRequestResult.SENT, Instant.now());
    }

    @Override
    @Transactional
    public void failed(MailTrack track, MailFailure failure, Integer replyCode) {
        requests.failed(track.id(), at(track), failure, replyCode, Instant.now());
    }

    @Override
    @Transactional
    public void gaveUp(MailTrack track, String to, MailFailure failure) {
        var domain = MailRequests.domain(to);
        if (failure == null) {
            requests.gaveUp(track.id(), at(track), MailRequestResult.FAILED, domain, Instant.now());
        } else {
            requests.gaveUp(track.id(), at(track), MailRequestResult.FAILED, failure, domain, Instant.now());
        }
    }

    private static Instant at(MailTrack track) {
        return Instant.ofEpochMilli(track.at());
    }
}
