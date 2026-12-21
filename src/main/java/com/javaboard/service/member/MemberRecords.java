package com.javaboard.service.member;

import com.javaboard.domain.member.User;
import com.javaboard.repository.member.SessionAccount;
import com.javaboard.repository.member.UserRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * How other features read member accounts: by id, username or public id, only what they need. Features outside the
 * member module use this rather than {@link UserRepository} ({@code ModuleBoundaryTest}), so the account table has one
 * owner; authentication ({@code security}), administrator accounts ({@code service/admin}) and points (the balance
 * column) keep their own queries.
 */
@Component
public class MemberRecords {

    private final UserRepository users;

    public MemberRecords(UserRepository users) {
        this.users = users;
    }

    /** The account, for a feature that links it (a post's author, a comment's writer). */
    @Transactional(readOnly = true)
    public Optional<User> find(Long id) {
        return id == null ? Optional.empty() : users.findById(id);
    }

    /** A reference to the account without reading it (only its id is used, e.g. as a message's sender). */
    public User reference(Long id) {
        return users.getReferenceById(id);
    }

    @Transactional(readOnly = true)
    public boolean exists(Long id) {
        return id != null && users.existsById(id);
    }

    @Transactional(readOnly = true)
    public Optional<User> findByUsername(String username) {
        return users.findByUsername(username);
    }

    @Transactional(readOnly = true)
    public Optional<Long> idOfUsername(String username) {
        return users.findIdByUsername(username);
    }

    @Transactional(readOnly = true)
    public Optional<Long> idOfPublicId(String publicId) {
        return users.findIdByPublicId(publicId);
    }

    /** When the member joined, their level and points, read without the rest of the account. */
    public record Standing(Instant joinedAt, int level, long points) {
    }

    /**
     * {@link Standing} of the member: on a page the level and points come from this request's session check
     * ({@link com.javaboard.security.CheckedAccount}) and only the join time is read; otherwise one small query.
     */
    @Transactional(readOnly = true)
    public Optional<Standing> standing(Long id) {
        var checked = com.javaboard.security.CheckedAccount.of(id)
                .filter(account -> account.counters() != null && account.counters().points() != null);
        if (checked.isPresent()) {
            var account = checked.get();
            return joinedAt(id).map(joined -> new Standing(joined, account.memberLevel(), account.counters().points()));
        }
        return users.findStandingById(id).stream().findFirst().map(row -> new Standing((Instant) row[0],
                ((Number) row[1]).intValue(), row[2] == null ? 0 : ((Number) row[2]).longValue()));
    }

    /** When the member joined, read without the rest of the account. */
    @Transactional(readOnly = true)
    public Optional<Instant> joinedAt(Long id) {
        return id == null ? Optional.empty() : users.findCreatedAtById(id);
    }

    /** Usernames by id, in one query of ids and usernames; ids without an account are left out. */
    @Transactional(readOnly = true)
    public Map<Long, String> usernames(Collection<Long> ids) {
        var names = new HashMap<Long, String>();
        if (!ids.isEmpty()) {
            for (var row : users.findUsernames(ids)) {
                names.put((Long) row[0], (String) row[1]);
            }
        }
        return names;
    }

    /** The session check's view of an ACTIVE account (see {@link UserRepository#findActiveSessionAccount}). */
    @Transactional(readOnly = true)
    public Optional<SessionAccount> activeSessionAccount(Long id) {
        return users.findActiveSessionAccount(id);
    }
}
