package com.javaboard.repository.mcp;

import com.javaboard.domain.mcp.McpClient;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;

public interface McpClientRepository extends JpaRepository<McpClient, Long> {

    Optional<McpClient> findByClientId(String clientId);

    /** How many apps registered from this address since then (a cap against scripts registering apps in a loop). */
    long countByIpAddressAndCreatedAtAfter(String ipAddress, Instant since);

    /** Apps registered before then that no member allowed (no sign-in and no code waiting). */
    @Modifying
    @Query("delete from McpClient c where c.createdAt < :before "
            + "and not exists (select s.id from AppSession s where s.mcpClientId = c.id) "
            + "and not exists (select a.id from McpAuthCode a where a.clientId = c.id)")
    int deleteUnused(Instant before);
}
