package com.javaboard.service.mailrequest;

import com.javaboard.domain.common.Sha256;
import com.javaboard.domain.maillog.MailRequest;
import com.javaboard.domain.maillog.MailRequestKind;
import com.javaboard.domain.maillog.MailRequestResult;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.maillog.MailRequestRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.mail.MailTrack;
import com.javaboard.service.member.MailRequestLog;
import com.javaboard.service.block.EmailDomain;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Records the requests for the mails that let a member in ({@link MailRequestKind}, {@link MailRequestLog}) in {@code mail_request_logs}:
 * kind, result, member, the request's IP and the SHA-256 of the address. The services that send those mails call it;
 * nothing of the link, code or mail is passed. A refused request is written in a transaction of its own, as the
 * caller often answers it with an error that rolls its own back.
 */
@Service
public class MailRequests implements MailRequestLog {

    /** Keeps these hashes apart from any other SHA-256 of an address. */
    private static final String HASH_PREFIX = "mail-request:";

    private final MailRequestRepository requests;
    private final NewTransaction separate;

    public MailRequests(MailRequestRepository requests, NewTransaction separate) {
        this.requests = requests;
        this.separate = separate;
    }

    /** A mail is queued for this request, in the caller's transaction; pass the track to {@code MailService.send}. */
    @Override
    @Transactional
    public MailTrack sending(MailRequestKind kind, Long userId, String email) {
        var row = requests.save(new MailRequest(kind, MailRequestResult.SENDING, userId, emailHash(email), ip()));
        return new MailTrack(row.getId(), row.getCreatedAt().toEpochMilli());
    }

    @Override
    public void refused(MailRequestKind kind, Long userId, String email, MailRequestResult result) {
        var hash = emailHash(email);
        var ip = ip();
        separate.run(() -> requests.save(new MailRequest(kind, result, userId, hash, ip)));
    }

    /** The stored form of a typed address (trimmed, lower case), also for searching; null for none. */
    public static String emailHash(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        return Sha256.hex(HASH_PREFIX + email.strip().toLowerCase(Locale.ROOT));
    }

    /** What is kept of the address of a mail that did not arrive, so its domain can be blocked; null for none. */
    static String domain(String email) {
        return EmailDomain.ofEmail(email).map(EmailDomain::name).orElse(null);
    }

    private static String ip() {
        return AuditRecorder.currentOrigin().ipAddress();
    }
}
