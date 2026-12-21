package com.javaboard.repository.message;

import com.javaboard.domain.message.MessageBlock;
import com.javaboard.domain.message.MessageBlockId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

public interface MessageBlockRepository extends JpaRepository<MessageBlock, MessageBlockId> {

    /** The members a member blocked, newest first. */
    @Query("select b from MessageBlock b join fetch b.blocked where b.id.blockerId = :blockerId order by b.createdAt desc")
    List<MessageBlock> findByBlocker(Long blockerId);

    /** The public ids of the members a member blocked (what pages and the app use to hide their posts and comments). */
    @Query("select b.blocked.publicId from MessageBlock b where b.id.blockerId = :blockerId")
    List<String> findBlockedPublicIds(Long blockerId);

    /** How many members a member blocked now. */
    @Query("select count(b) from MessageBlock b where b.id.blockerId = :blockerId")
    long countByBlocker(Long blockerId);

    /** Among {@code others}, those who blocked {@code userId} or whom {@code userId} blocked. */
    @Query("select case when b.id.blockerId = :userId then b.id.blockedId else b.id.blockerId end from MessageBlock b "
            + "where (b.id.blockerId = :userId and b.id.blockedId in :others) "
            + "or (b.id.blockedId = :userId and b.id.blockerId in :others)")
    List<Long> blockedEitherWay(Long userId, Collection<Long> others);

    /**
     * {@code [blockedId, count, latest]}: members by how many members blocked them, most first (the admin list of
     * blocks; {@code idx_message_blocks_blocked}).
     */
    @Query(value = "select b.id.blockedId, count(b), max(b.createdAt) from MessageBlock b group by b.id.blockedId "
            + "order by count(b) desc, max(b.createdAt) desc",
            countQuery = "select count(distinct b.id.blockedId) from MessageBlock b")
    org.springframework.data.domain.Page<Object[]> mostBlocked(org.springframework.data.domain.Pageable pageable);

    /** {@code [createdAt, reason]} of the blocks of one member, newest first (not who blocked them). */
    @Query(value = "select b.createdAt, b.reason from MessageBlock b where b.id.blockedId = :blockedId order by b.createdAt desc",
            countQuery = "select count(b) from MessageBlock b where b.id.blockedId = :blockedId")
    org.springframework.data.domain.Page<Object[]> reasonsFor(@org.springframework.data.repository.query.Param("blockedId") Long blockedId,
                                                              org.springframework.data.domain.Pageable pageable);
}
