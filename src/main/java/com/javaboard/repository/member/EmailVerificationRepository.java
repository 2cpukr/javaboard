package com.javaboard.repository.member;

import com.javaboard.domain.member.EmailVerification;
import com.javaboard.domain.member.User;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;

public interface EmailVerificationRepository extends JpaRepository<EmailVerification, Long> {

    @EntityGraph(attributePaths = "user")
    Optional<EmailVerification> findByTokenHashAndPurpose(String tokenHash, String purpose);

    boolean existsByUserAndPurposeAndCreatedAtAfter(User user, String purpose, Instant after);

    /** When the newest mail of this purpose went out; null when there is none. */
    @Query("select max(e.createdAt) from EmailVerification e where e.user = :user and e.purpose = :purpose")
    Instant lastIssuedAt(@Param("user") User user, @Param("purpose") String purpose);

    boolean existsByUserAndEmailAndPurposeInAndVerifiedAtIsNullAndExpiresAtAfter(User user, String email,
                                                                                 Collection<String> purposes, Instant now);

    /** The newest row of this purpose whose link still works. */
    Optional<EmailVerification> findFirstByUserAndPurposeAndVerifiedAtIsNullAndExpiresAtAfterOrderByIdDesc(User user, String purpose,
                                                                                                            Instant now);

    long countByUserAndPurposeAndCreatedAtAfter(User user, String purpose, Instant after);

    long countByCreatedAtAfter(Instant after);

    /** Drops the account's rows of one purpose that expired before {@code now} (kept while they count or may still be used). */
    @Modifying
    @Query("delete from EmailVerification e where e.user = :user and e.purpose = :purpose and e.expiresAt < :now")
    int deleteExpired(@Param("user") User user, @Param("purpose") String purpose, @Param("now") Instant now);

    /** Drops every row that expired before {@code before} (the nightly cleanup, {@code EmailTokenCleanup}). */
    @Modifying
    @Query("delete from EmailVerification e where e.expiresAt < :before")
    int deleteAllExpired(@Param("before") Instant before);

    /** Marks the account's unused rows of one purpose as used, so only the newest link works. */
    @Modifying
    @Query("update EmailVerification e set e.verifiedAt = :now where e.user = :user and e.purpose = :purpose "
            + "and e.verifiedAt is null")
    int useAll(@Param("user") User user, @Param("purpose") String purpose, @Param("now") Instant now);

    /** Marks one row used; 0 when another request used it first. */
    @Modifying
    @Query("update EmailVerification e set e.verifiedAt = :now where e.id = :id and e.verifiedAt is null")
    int use(@Param("id") Long id, @Param("now") Instant now);
}
