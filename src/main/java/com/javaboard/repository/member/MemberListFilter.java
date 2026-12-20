package com.javaboard.repository.member;

import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.dto.common.SearchWords;
import com.javaboard.domain.security.AdminUser;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.Locale;

/**
 * Which accounts an admin member list shows: not administrators (no {@code admin_users} row, or a dismissed appointee), with {@code status}
 * ({@code withStatus}) or without it, at {@code level} when given, only in {@code only} status when given, and only
 * those whose username, nickname or email holds {@code search} when given (any case); for reading a page from where
 * the last one ended (keyset paging by id, see {@code MemberQueryService}).
 */
public record MemberListFilter(MemberStatus status, boolean withStatus, Integer level, MemberStatus only, String search) {

    public MemberListFilter(MemberStatus status, boolean withStatus, Integer level) {
        this(status, withStatus, level, null, null);
    }

    /** No status or search narrows the list: the counting and position queries of the plain lists serve it. */
    public boolean plain() {
        return only == null && search == null;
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
            if (only != null) {
                conditions.add(cb.equal(root.get("status"), only));
            }
            if (search != null) {
                var pattern = SearchWords.likePattern(search.toLowerCase(Locale.ROOT));
                var profiles = query.subquery(Integer.class);
                var profile = profiles.from(UserProfile.class);
                profiles.select(cb.literal(1)).where(cb.equal(profile.get("user"), root),
                        cb.or(cb.like(cb.lower(profile.get("nickname")), pattern, '\\'),
                                cb.like(cb.lower(profile.get("email")), pattern, '\\')));
                conditions.add(cb.or(cb.like(cb.lower(root.get("username")), pattern, '\\'), cb.exists(profiles)));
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
