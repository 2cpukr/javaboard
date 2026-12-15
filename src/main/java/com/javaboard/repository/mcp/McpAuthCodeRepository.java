package com.javaboard.repository.mcp;

import com.javaboard.domain.mcp.McpAuthCode;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;

public interface McpAuthCodeRepository extends JpaRepository<McpAuthCode, Long> {

    /** Locked, so one code cannot be traded twice at once. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<McpAuthCode> findByCodeHash(String codeHash);

    @Modifying
    @Query("delete from McpAuthCode c where c.expiresAt < :now")
    int deleteExpired(Instant now);
}
