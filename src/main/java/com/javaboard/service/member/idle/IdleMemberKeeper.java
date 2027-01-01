package com.javaboard.service.member.idle;

import java.time.Instant;
import java.util.Collection;
import java.util.Set;

/**
 * A module's say in which members who stopped coming are kept all the same ({@link IdleMemberCleanup}): something paid
 * for and not used up, or an order under way. A bean per module; while one keeps a member, they are neither told nor purged.
 */
public interface IdleMemberKeeper {

    /** Of these members, the ones to keep. {@code lastVisitBefore}: a member here since then would not be idle. */
    Set<Long> kept(Collection<Long> memberIds, Instant lastVisitBefore);
}
