package com.javaboard.repository.giveaway;

import com.javaboard.domain.giveaway.GiveawayEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface GiveawayEntryRepository extends JpaRepository<GiveawayEntry, Long> {

    Optional<GiveawayEntry> findByGiveawayIdAndUserId(Long giveawayId, Long userId);

    long countByGiveawayId(Long giveawayId);

    /** Every application in the order they came (the draw). */
    List<GiveawayEntry> findByGiveawayIdOrderByIdAsc(Long giveawayId);

    @Query("select e.userId from GiveawayEntry e where e.giveawayId = :giveawayId and e.winner = true order by e.id")
    List<Long> findWinnerIds(@Param("giveawayId") Long giveawayId);

    @Modifying
    @Query("delete from GiveawayEntry e where e.giveawayId = :giveawayId")
    int deleteByGiveaway(@Param("giveawayId") Long giveawayId);

    @Modifying
    @Query("delete from GiveawayEntry e where e.giveawayId in :giveawayIds")
    int deleteByGiveaways(@Param("giveawayIds") Collection<Long> giveawayIds);

    @Modifying
    @Query("delete from GiveawayEntry e where e.userId = :userId")
    int deleteByUser(@Param("userId") Long userId);
}
