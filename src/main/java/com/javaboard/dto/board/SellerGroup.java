package com.javaboard.dto.board;

import com.javaboard.domain.member.UserGroupMember;
import org.springframework.data.jpa.domain.Specification;

/**
 * The member group whose posts a board's list leaves out under "일반판매" ({@code BoardSkin.sellerGroup},
 * {@code ?general=true}): the members in it now, while the group is active.
 */
public record SellerGroup(Long id) {

    /** The posts of everyone else (a notice is not among them), for either view of a post ({@code Article}, {@code ArticleSummary}). */
    public <T> Specification<T> others() {
        return (root, query, cb) -> {
            var sellers = query.subquery(Long.class);
            var member = sellers.from(UserGroupMember.class);
            sellers.select(member.get("id").get("userId")).where(cb.equal(member.get("id").get("groupId"), id),
                    cb.isTrue(member.get("group").get("isActive")));
            var author = root.get("author").<Long>get("id");
            return cb.and(cb.isFalse(root.get("notice")), cb.or(cb.isNull(root.get("author")), cb.not(author.in(sellers))));
        };
    }
}
