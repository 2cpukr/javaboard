package com.javaboard.service.presence;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Numbers for the rows of the 현재 접속자 list, which are in memory and have no id of their own: each visitor keeps one
 * while remembered, and it says nothing of who they are. Counted from the time of the start, so that a number from
 * before a restart (an open page, the audit log) is nobody else's.
 */
@Component
public class VisitorRows {

    private final AtomicLong last = new AtomicLong(Instant.now().toEpochMilli());

    public long next() {
        return last.incrementAndGet();
    }
}
