package com.javaboard.service.member;

import com.javaboard.repository.member.UserProfileRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * One member's writes checked against their limits one at a time: a limit counts what the member already wrote and then
 * saves one more, so requests sent at the same moment (many tabs, a script) would all count the same and all pass.
 * {@link #hold} locks the member's profile row until the caller's transaction ends; the member's next request waits
 * there and then counts what this one saved. The profile row, not the account row: points and unread counts lock and
 * update the account row (also another member's, e.g. a message's receiver), and waiting on those could deadlock.
 * Other members never wait.
 */
@Component
public class MemberWriteGate {

    private final UserProfileRepository profiles;

    public MemberWriteGate(UserProfileRepository profiles) {
        this.profiles = profiles;
    }

    /** Holds the member's gate until the caller's transaction ends (nothing for a visitor or an account without profile). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void hold(Long memberId) {
        if (memberId != null) {
            profiles.lockRow(memberId);
        }
    }
}
