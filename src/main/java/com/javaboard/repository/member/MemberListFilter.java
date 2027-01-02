package com.javaboard.repository.member;

import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserGroupMember;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.domain.security.AdminUser;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.Locale;

/**
 * Which accounts an admin member list shows: not administrators (no {@code admin_users} row, or a dismissed appointee), with {@code status}
 * ({@code withStatus}) or without it, at {@code level} when given, in the group {@code groupId} when given, only in {@code only} status when given, and only
 * those whose username, nickname or email is {@code search} when given (the whole of it, in any case: the list masks them
 * and parts would tell them letter by letter); for reading a page from where the last one ended (keyset paging by id, see {@code MemberQueryService}).
 */
public record MemberListFilter(MemberStatus status, boolean withStatus, Integer level, Long groupId, MemberStatus only, String search) {

    public MemberListFilter(MemberStatus status, boolean withStatus, Integer level) {
        this(status, withStatus, level, null, null, null);
    }

    /** No group, status or search narrows the list: the counting and position queries of the plain lists serve it. */
    public boolean plain() {
        return groupId == null && only == null && search == null;
    }

    /** The filter's members with an id below {@code before} (null: no bound) and above {@code after} (null: none). */
    public Specification<User> between(Long after, Long before) {
        return (root, query, cb) -> {
            var admins = query.subquery(Integer.class);
            var admin = admins.from(AdminUser.class);
            // As AdminUser.managedAsMember: only a dismissed appointee's row leaves the account in the list.
            admins.select(cb.literal(1)).where(cb.equal(admin.get("user"), root),
                    cb.or(cb.isTrue(admin.get("isActive")), cb.isFalse(admin.get("appointed"))));
            var conditions = new ArrayList<Predicate>();
            conditions.add(withStatus ? cb.equal(root.get("status"), status) : cb.notEqual(root.get("status"), status));
            if (withStatus) {
                conditions.add(cb.isNull(root.get("purgedAt")));
            }
            conditions.add(cb.not(cb.exists(admins)));
            if (level != null) {
                conditions.add(cb.equal(root.get("memberLevel"), level));
            }
            if (groupId != null) {
                var memberships = query.subquery(Integer.class);
                var membership = memberships.from(UserGroupMember.class);
                memberships.select(cb.literal(1)).where(cb.equal(membership.get("id").get("userId"), root.get("id")),
                        cb.equal(membership.get("id").get("groupId"), groupId));
                conditions.add(cb.exists(memberships));
            }
            if (only != null) {
                conditions.add(cb.equal(root.get("status"), only));
            }
            if (search != null) {
                var words = search.toLowerCase(Locale.ROOT);
                var profiles = query.subquery(Integer.class);
                var profile = profiles.from(UserProfile.class);
                profiles.select(cb.literal(1)).where(cb.equal(profile.get("user"), root),
                        cb.or(cb.equal(cb.lower(profile.get("nickname")), words),
                                cb.equal(cb.lower(profile.get("email")), words)));
                conditions.add(cb.or(cb.equal(cb.lower(root.get("username")), words), cb.exists(profiles)));
            }
            if (after != null) {
                conditions.add(cb.greaterThan(root.get("id"), after));
            }
            if (before != null) {
                conditions.add(cb.lessThan(root.get("id"), before));
            }
            return cb.and(conditions.toArray(Predicate[]::new));
        };
    }
}
