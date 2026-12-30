package com.javaboard.repository.link;

import com.javaboard.domain.link.LinkDetail;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Optional;

public interface LinkDetailRepository extends JpaRepository<LinkDetail, Long> {

    Optional<LinkDetail> findByAddressKey(String addressKey);

    /** How often one was made since then (the daily limit). */
    long countByTriedAtGreaterThanEqual(Instant since);
}
