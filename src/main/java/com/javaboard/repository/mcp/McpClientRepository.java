package com.javaboard.repository.mcp;

import com.javaboard.domain.mcp.McpClient;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;

public interface McpClientRepository extends JpaRepository<McpClient, Long> {

    Optional<McpClient> findByClientId(String clientId);

    /** What says which app this is (its addresses), for the blocked apps check on each call without the whole row. */
    record Addresses(String clientId, String redirectUris, Instant documentExpiresAt) {
    }

    @Query("select new com.javaboard.repository.mcp.McpClientRepository$Addresses(c.clientId, c.redirectUris, c.documentExpiresAt) "
            + "from McpClient c where c.id = :id")
    Optional<Addresses> findAddressesById(Long id);

    /** An app a member wrote with, without its times and registration address. */
    record Written(Long id, String name, String clientId, String redirectUris, Instant documentExpiresAt) {
    }

    @Query("select new com.javaboard.repository.mcp.McpClientRepository$Written(c.id, c.clientName, c.clientId, c.redirectUris, "
            + "c.documentExpiresAt) from McpClient c where c.written = true order by c.clientName, c.id")
    java.util.List<Written> findWritten();

    /** How many apps registered from this address since then (a cap against scripts registering apps in a loop). */
    long countByIpAddressAndCreatedAtAfter(String ipAddress, Instant since);

    /** Marks an app a member wrote with, once. */
    @Modifying
    @Query("update McpClient c set c.written = true where c.id = :id and c.written = false")
    int markWritten(Long id);

    /** The registration address is only for the hourly cap: not kept with an app that stays because it wrote. */
    @Modifying
    @Query("update McpClient c set c.ipAddress = '' where c.written = true and c.createdAt < :before and c.ipAddress <> ''")
    int forgetAddresses(Instant before);

    /** Apps registered before then that no member allowed (no sign-in and no code waiting) and none wrote with. */
    @Modifying
    @Query("delete from McpClient c where c.createdAt < :before and c.written = false "
            + "and not exists (select s.id from AppSession s where s.mcpClientId = c.id) "
            + "and not exists (select a.id from McpAuthCode a where a.clientId = c.id)")
    int deleteUnused(Instant before);
}
