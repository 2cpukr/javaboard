package com.javaboard.service.adcheck;

import com.javaboard.domain.adcheck.AdCheckWaiting;
import com.javaboard.repository.adcheck.AdCheckWaitingRepository;
import com.javaboard.repository.common.NewTransaction;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * The posts and comments no AI has looked at yet, because the day's limit was reached or none answered (user decision
 * 2027-01-01): {@link AdCheckLater} looks at them when it can. Forgotten after {@link #KEEP}.
 */
@Component
class AdCheckBacklog {

    static final Duration KEEP = Duration.ofDays(30);

    private final AdCheckWaitingRepository waiting;
    private final NewTransaction transaction;

    AdCheckBacklog(AdCheckWaitingRepository waiting, NewTransaction transaction) {
        this.waiting = waiting;
        this.transaction = transaction;
    }

    void keep(LookedAt missed) {
        if (waiting.existsByTargetTypeAndTargetId(missed.target(), missed.id())) {
            return;
        }
        try {
            transaction.run(() -> waiting.save(new AdCheckWaiting(missed.target(), missed.id(), Instant.now())));
        } catch (DataIntegrityViolationException e) {
            // Another server keeps it already.
        }
    }

    void forget(LookedAt seen) {
        transaction.run(() -> waiting.forget(seen.target(), seen.id()));
    }

    void forgetOld() {
        transaction.run(() -> waiting.forgetBefore(Instant.now().minus(KEEP)));
    }

    Optional<AdCheckWaiting> next() {
        return waiting.findFirstByOrderByTriesAscIdDesc();
    }

    /** {@code false} when another server took it meanwhile. */
    boolean claim(AdCheckWaiting row) {
        return transaction.get(() -> waiting.claim(row.getId(), row.getTries())) > 0;
    }

    long count() {
        return waiting.count();
    }
}
