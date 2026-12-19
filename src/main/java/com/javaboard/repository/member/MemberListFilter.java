package com.javaboard.repository.member;

import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminUser;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;

/**
 * Which accounts an admin member list shows: not administrators (no {@code admin_users} row, or a dismissed appointee), with {@code status}
 * ({@code withStatus}) or without it, at {@code level} when given; for reading a page from where the last one ended
 * (keyset paging by id, see {@code MemberQueryService}).
 */
public record MemberListFilter(MemberStatus status, boolean withStatus, Integer level) {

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
