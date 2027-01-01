package com.javaboard.repository.app;

import com.javaboard.domain.app.AppSignInCode;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface AppSignInCodeRepository extends JpaRepository<AppSignInCode, Long> {

    /** Locked, so a code is traded only once. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AppSignInCode> findByCodeHash(String codeHash);

    /** Only looked at, not taken: PostgreSQL refuses the lock above in a read-only transaction. */
    @Query("select c from AppSignInCode c where c.codeHash = :codeHash")
    Optional<AppSignInCode> look(@Param("codeHash") String codeHash);

    @Modifying
    @Query("delete from AppSignInCode c where c.expiresAt < :now")
    int deleteExpired(@Param("now") Instant now);
}
