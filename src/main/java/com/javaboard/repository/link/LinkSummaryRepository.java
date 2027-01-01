package com.javaboard.repository.link;

import com.javaboard.domain.link.LinkSummary;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface LinkSummaryRepository extends JpaRepository<LinkSummary, Long> {

    Optional<LinkSummary> findByAddressKey(String addressKey);

    /** The summaries of these links that have something to show. */
    @Query("SELECT link FROM LinkSummary link WHERE link.addressKey IN :addressKeys AND (link.title IS NOT NULL OR link.source IS NOT NULL)")
    List<LinkSummary> findWritten(@Param("addressKeys") Collection<String> addressKeys);

    /** How often the AI was asked since then (the daily limit). */
    long countByAskedAtGreaterThanEqual(Instant since);

    /** Adds to how often a link was opened; 0 when there is no such link. */
    @Modifying
    @Query("UPDATE LinkSummary link SET link.opens = link.opens + :opens WHERE link.id = :id")
    int addOpens(@Param("id") Long id, @Param("opens") long opens);
}
