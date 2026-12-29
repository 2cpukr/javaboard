package com.javaboard.repository.link;

import com.javaboard.domain.link.LinkSummary;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface LinkSummaryRepository extends JpaRepository<LinkSummary, Long> {

    Optional<LinkSummary> findByAddressKey(String addressKey);

    /** The summaries of these links that have something to show. */
    List<LinkSummary> findByAddressKeyInAndTitleIsNotNull(Collection<String> addressKeys);

    /** How often the AI was asked since then (the daily limit). */
    long countByAskedAtGreaterThanEqual(Instant since);
}
