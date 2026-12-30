package com.javaboard.repository.giveaway;

import com.javaboard.domain.giveaway.GiveawayEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface GiveawayEntryRepository extends JpaRepository<GiveawayEntry, Long> {

    Optional<GiveawayEntry> findByGiveawayIdAndUserId(Long giveawayId, Long userId);

    long countByGiveawayId(Long giveawayId);

    /** Every application in the order they came (a drawn ladder's lanes). */
    List<GiveawayEntry> findByGiveawayIdOrderByIdAsc(Long giveawayId);

    List<GiveawayEntry> findByGiveawayIdAndLadderLane(Long giveawayId, Integer ladderLane);

    /**
     * The applications of members who are still ACTIVE, in the order they came (the draw): one who withdrew or was
     * blocked since takes no place and pays nothing.
     */
    @Query("select e from GiveawayEntry e join User u on u.id = e.userId where e.giveawayId = :giveawayId "
            + "and u.status = com.javaboard.domain.member.MemberStatus.ACTIVE order by e.id")
    List<GiveawayEntry> findActive(@Param("giveawayId") Long giveawayId);

    /** How many of {@link #findActive} there are. */
    @Query("select count(e) from GiveawayEntry e join User u on u.id = e.userId where e.giveawayId = :giveawayId "
            + "and u.status = com.javaboard.domain.member.MemberStatus.ACTIVE")
    long countActive(@Param("giveawayId") Long giveawayId);

    @Query("select e.userId from GiveawayEntry e where e.giveawayId = :giveawayId and e.winner = true order by e.id")
    List<Long> findWinnerIds(@Param("giveawayId") Long giveawayId);

    @Modifying
    @Query("delete from GiveawayEntry e where e.giveawayId = :giveawayId")
    int deleteByGiveaway(@Param("giveawayId") Long giveawayId);

    @Modifying
    @Query("delete from GiveawayEntry e where e.userId = :userId")
    int deleteByUser(@Param("userId") Long userId);
}
