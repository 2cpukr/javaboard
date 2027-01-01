package com.javaboard.service.member;

import com.javaboard.domain.member.User;
import com.javaboard.repository.member.SessionAccount;
import com.javaboard.dto.common.AccountRules;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.block.EmailDomain;
import com.javaboard.service.block.EmailDomainUsers;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * How other features read member accounts: by id, username or public id, only what they need. Features outside the
 * member module use this rather than {@link UserRepository} ({@code ModuleBoundaryTest}), so the account table has one
 * owner; authentication ({@code security}), administrator accounts ({@code service/admin}) and points (the balance
 * column) keep their own queries.
 */
@Component
public class MemberRecords implements EmailDomainUsers {

    private final UserRepository users;
    private final UserProfileRepository profiles;

    public MemberRecords(UserRepository users, UserProfileRepository profiles) {
        this.users = users;
        this.profiles = profiles;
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

    /** The username of the account with this whole nickname. */
    @Transactional(readOnly = true)
    public Optional<String> usernameOf(String nickname) {
        return profiles.findUsernameByNickname(AccountRules.normalizeNickname(nickname));
    }

    /**
     * The accounts a log search means by a whole nickname (as it is now) or username: none, one, or two when one
     * account's nickname is another's username. Records keep the account's id, so its earlier nicknames' records are found too.
     */
    @Transactional(readOnly = true)
    public Set<Long> idsNamed(String name) {
        var ids = new HashSet<Long>();
        profiles.findIdByNickname(AccountRules.normalizeNickname(name)).ifPresent(ids::add);
        users.findIdByUsername(AccountRules.normalizeUsername(name)).ifPresent(ids::add);
        return ids;
    }

    /** Members not withdrawn. */
    @Override
    @Transactional(readOnly = true)
    public long count(EmailDomain domain) {
        return profiles.countByEmailLike("%@" + domain.name(), "%." + domain.name());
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

    /** {@link #joinedAt(Long)} by id, in one query; ids without an account are left out. */
    @Transactional(readOnly = true)
    public Map<Long, Instant> joinedAt(Collection<Long> ids) {
        var joined = new HashMap<Long, Instant>();
        if (!ids.isEmpty()) {
            users.findCreatedAtOf(ids).forEach(row -> joined.put((Long) row[0], (Instant) row[1]));
        }
        return joined;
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

    /** Nicknames by id, in one query; ids without an account or a nickname are left out. */
    @Transactional(readOnly = true)
    public Map<Long, String> nicknames(Collection<Long> ids) {
        var names = new HashMap<Long, String>();
        if (!ids.isEmpty()) {
            for (var row : profiles.findNicknameTexts(ids)) {
                names.put((Long) row[0], (String) row[1]);
            }
        }
        return names;
    }

    /** Of these accounts, the ACTIVE ones at level 2 or above (who may be given permissions), by id, at most {@code most}. */
    @Transactional(readOnly = true)
    public List<Long> activeAmong(Collection<Long> ids, int most) {
        return ids.isEmpty() ? List.of() : users.findActiveIds(ids, Limit.of(most));
    }

    /** The session check's view of an ACTIVE account (see {@link UserRepository#findActiveSessionAccount}). */
    @Transactional(readOnly = true)
    public Optional<SessionAccount> activeSessionAccount(Long id) {
        return users.findActiveSessionAccount(id);
    }
}
