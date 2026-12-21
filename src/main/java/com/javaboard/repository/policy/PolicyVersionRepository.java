package com.javaboard.repository.policy;

import com.javaboard.domain.policy.PolicyVersion;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PolicyVersionRepository extends JpaRepository<PolicyVersion, Long> {

    /** A version for a list: everything but its text. */
    record Summary(Long id, String policyId, int contentLength, Instant effectiveAt, Instant promotedAt,
                   Instant retiredAt, String publishedBy) {
    }

    /** The earlier versions of every document, newest first, without their texts (the admin screen's lists). */
    @Query("select new com.javaboard.repository.policy.PolicyVersionRepository$Summary(v.id, v.policyId, "
            + "v.contentLength, v.effectiveAt, v.promotedAt, v.retiredAt, v.publishedBy) from PolicyVersion v "
            + "where v.retiredAt is not null order by v.effectiveAt desc, v.id desc")
    List<Summary> findEarlier();

    /** The official and scheduled versions of every document (at most a few each), oldest first. */
    @Query("select v from PolicyVersion v where v.retiredAt is null order by v.effectiveAt, v.id")
    List<PolicyVersion> findLive();

    /** The document's official and scheduled versions, locked, oldest first: publishing and promoting go one at a time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from PolicyVersion v where v.policyId = :policyId and v.retiredAt is null order by v.effectiveAt, v.id")
    List<PolicyVersion> lockLive(@Param("policyId") String policyId);

    /** The documents with a scheduled version whose day has come. */
    @Query("select distinct v.policyId from PolicyVersion v where v.promotedAt is null and v.effectiveAt <= :now")
    List<String> findDuePolicyIds(@Param("now") Instant now);

    /** The document's scheduled version, if any (the public page's notice). */
    @Query("select new com.javaboard.repository.policy.PolicyVersionRepository$Summary(v.id, v.policyId, "
            + "v.contentLength, v.effectiveAt, v.promotedAt, v.retiredAt, v.publishedBy) from PolicyVersion v "
            + "where v.policyId = :policyId and v.promotedAt is null and v.retiredAt is null")
    Optional<Summary> findScheduled(@Param("policyId") String policyId);

    /** The document's scheduled version with its text (the page that shows it before its day). */
    @Query("select v from PolicyVersion v where v.policyId = :policyId and v.promotedAt is null and v.retiredAt is null")
    Optional<PolicyVersion> findScheduledVersion(@Param("policyId") String policyId);

    Optional<PolicyVersion> findByIdAndPolicyId(Long id, String policyId);
}
