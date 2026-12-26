package com.javaboard.service.member;

import com.javaboard.domain.member.User;
import com.javaboard.security.LoginAttemptLimiter;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/**
 * Members who cannot sign in for a while because of wrong passwords ({@link LoginAttemptLimiter}): shown on the member
 * list and let in again by an administrator. Has nothing to do with a member an administrator blocked
 * ({@link MemberSuspensions}).
 */
@Component
public class MemberSignInLocks {

    private final LoginAttemptLimiter limits;

    public MemberSignInLocks(LoginAttemptLimiter limits) {
        this.limits = limits;
    }

    /** When each locked member may try again, by id: the later of the account's lock and one at an address they typed from. */
    Map<Long, Instant> of(Collection<User> users) {
        var now = Instant.now();
        var atAddresses = limits.lockedAnywhere(users.stream().map(User::getUsername).toList());
        var until = new HashMap<Long, Instant>();
        for (var user : users) {
            var atAddress = atAddresses.get(user.getUsername());
            if (atAddress != null) {
                until.put(user.getId(), atAddress);
            }
            if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
                until.merge(user.getId(), user.getLockedUntil(), (a, b) -> a.isAfter(b) ? a : b);
            }
        }
        return until;
    }

    /** Wrong passwords so far no longer keep the member out. */
    void release(User user) {
        user.setLockedUntil(null); // The row is written below; a view made from this user shows it too.
        limits.forget(user.getUsername());
    }
}
