package com.javaboard.repository.link;

import com.javaboard.domain.link.LinkDetail;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;

public interface LinkDetailRepository extends JpaRepository<LinkDetail, Long> {

    Optional<LinkDetail> findByAddressKey(String addressKey);

    @Modifying
    @Query("DELETE FROM LinkDetail detail WHERE detail.addressKey = :addressKey")
    void deleteByAddressKey(String addressKey);

    /** How often one was made since then (the daily limit). */
    long countByTriedAtGreaterThanEqual(Instant since);
}
