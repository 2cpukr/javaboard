package com.javaboard.repository.member;

import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.dto.common.SearchWords;
import com.javaboard.domain.security.AdminUser;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.Locale;
import java.util.function.Function;

/**
 * Which accounts an admin member list shows: not administrators (no {@code admin_users} row, or a dismissed appointee), with {@code status}
 * ({@code withStatus}) or without it, at {@code level} when given, only in {@code only} status when given, and only
 * those whose username, nickname or email holds {@code search} when given (any case; with {@code wholeOnly} a username
 * or email only when it is the whole of it); for reading a page from where the last one ended (keyset paging by id, see {@code MemberQueryService}).
 */
public record MemberListFilter(MemberStatus status, boolean withStatus, Integer level, MemberStatus only, String search,
                               boolean wholeOnly) {

    public MemberListFilter(MemberStatus status, boolean withStatus, Integer level) {
        this(status, withStatus, level, null, null, false);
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
                var words = search.toLowerCase(Locale.ROOT);
                var pattern = SearchWords.likePattern(words);
                Function<Expression<String>, Predicate> masked = value -> wholeOnly ? cb.equal(cb.lower(value), words)
                        : cb.like(cb.lower(value), pattern, '\\');
                var profiles = query.subquery(Integer.class);
                var profile = profiles.from(UserProfile.class);
                profiles.select(cb.literal(1)).where(cb.equal(profile.get("user"), root),
                        cb.or(cb.like(cb.lower(profile.get("nickname")), pattern, '\\'),
                                masked.apply(profile.get("email"))));
                conditions.add(cb.or(masked.apply(root.get("username")), cb.exists(profiles)));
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
