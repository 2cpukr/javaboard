package com.javaboard.repository.marketing;

import com.javaboard.domain.marketing.MarketingFailure;
import com.javaboard.domain.marketing.MarketingKind;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;

public interface MarketingFailureRepository extends JpaRepository<MarketingFailure, Long> {

    String ROW = "select new com.javaboard.repository.marketing.MarketingFailureRow(f.id, f.campaignId, c.title, c.channel, "
            + "f.userId, f.reason, f.createdAt) from MarketingFailure f join MarketingCampaign c on c.id = f.campaignId";

    /** The failures of the mailings {@link MarketingCampaignRepository#findEnded} finds. */
    @Query(value = ROW + MarketingCampaignRepository.ENDED + " order by f.id desc", countQuery = "select count(f) "
            + "from MarketingFailure f join MarketingCampaign c on c.id = f.campaignId" + MarketingCampaignRepository.ENDED)
    Page<MarketingFailureRow> findOfEnded(@Param("from") Instant from, @Param("until") Instant until,
                                          @Param("kinds") Collection<MarketingKind> kinds, @Param("title") String title,
                                          Pageable pageable);

    @Query(value = ROW + " where f.campaignId = :campaignId order by f.id desc",
            countQuery = "select count(f) from MarketingFailure f where f.campaignId = :campaignId")
    Page<MarketingFailureRow> findRows(@Param("campaignId") Long campaignId, Pageable pageable);

    @Modifying
    @Query("delete from MarketingFailure f where f.campaignId = :campaignId")
    int deleteByCampaign(@Param("campaignId") Long campaignId);
}
