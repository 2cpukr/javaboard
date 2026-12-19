package com.javaboard.repository.marketing;

import com.javaboard.domain.marketing.MarketingFailure;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MarketingFailureRepository extends JpaRepository<MarketingFailure, Long> {

    String ROW = "select new com.javaboard.repository.marketing.MarketingFailureRow(f.id, f.campaignId, c.title, c.channel, "
            + "f.userId, f.reason, f.createdAt) from MarketingFailure f join MarketingCampaign c on c.id = f.campaignId";

    @Query(value = ROW + " order by f.id desc", countQuery = "select count(f) from MarketingFailure f")
    Page<MarketingFailureRow> findRows(Pageable pageable);

    @Query(value = ROW + " where f.campaignId = :campaignId order by f.id desc",
            countQuery = "select count(f) from MarketingFailure f where f.campaignId = :campaignId")
    Page<MarketingFailureRow> findRows(@Param("campaignId") Long campaignId, Pageable pageable);

    @Modifying
    @Query("delete from MarketingFailure f where f.campaignId = :campaignId")
    int deleteByCampaign(@Param("campaignId") Long campaignId);
}
