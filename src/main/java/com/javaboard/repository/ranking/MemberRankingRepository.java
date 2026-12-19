package com.javaboard.repository.ranking;

import com.javaboard.domain.ranking.MemberRanking;
import com.javaboard.domain.ranking.RankingPeriod;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;

public interface MemberRankingRepository extends JpaRepository<MemberRanking, Long> {

    /** The places of a counted period up to this rank, by category then place. */
    @Query("select r from MemberRanking r where r.periodId = :periodId and r.rankNo <= :maxRank "
            + "order by r.category, r.rankNo, r.id")
    List<MemberRanking> findPlaces(Long periodId, int maxRank);

    /** The places of older periods of this kind (removed before the periods themselves). */
    @Modifying
    @Query("delete from MemberRanking r where r.periodId in (select p.id from MemberRankingPeriod p "
            + "where p.periodType = :periodType and p.periodStart < :start)")
    int deleteBefore(RankingPeriod periodType, LocalDate start);
}
