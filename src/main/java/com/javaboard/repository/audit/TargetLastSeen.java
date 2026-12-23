package com.javaboard.repository.audit;

import java.time.Instant;

/** One thing an account's audited actions were about, and when the last of them was. */
public interface TargetLastSeen {

    String getTargetId();

    Instant getLastSeen();
}
