package com.javaboard.domain.mcp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.List;

/**
 * An AI app that registered itself for the MCP connector (V63 {@code mcp_clients}, OAuth dynamic client registration):
 * a public client with no secret, its name shown to members when they allow it, and the addresses it may be sent back
 * to after a member allows it ({@code redirect_uris}, one per line).
 */
@Entity
@Table(name = "mcp_clients", uniqueConstraints =
        @UniqueConstraint(name = "uq_mcp_clients_client_id", columnNames = "client_id"))
public class McpClient {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "client_id", nullable = false, length = 255)
    private String clientId;

    @Column(name = "client_name", nullable = false, length = 100)
    private String clientName;

    @Column(name = "redirect_uris", nullable = false, length = 2600)
    private String redirectUris;

    @Column(name = "ip_address", nullable = false, length = 45)
    private String ipAddress;

    /** For an app known by its metadata document (CIMD): when to read the document again; null for a registered app. */
    @Column(name = "document_expires_at")
    private Instant documentExpiresAt;

    /** A member wrote, edited or deleted something on a board with it (V159): kept, so the records keep its name. */
    @org.hibernate.annotations.ColumnDefault("false")
    @Column(name = "has_written", nullable = false)
    private boolean written;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected McpClient() {
    }

    public McpClient(String clientId, String clientName, List<String> redirectUris, String ipAddress) {
        this.clientId = clientId;
        this.clientName = clientName;
        this.redirectUris = String.join("\n", redirectUris);
        this.ipAddress = ipAddress;
    }

    /** An app known by its client ID metadata document (CIMD), whose {@code clientId} is the document's address. */
    public static McpClient fromDocument(String clientId, String clientName, List<String> redirectUris,
                                         String ipAddress, Instant expiresAt) {
        var client = new McpClient(clientId, clientName, redirectUris, ipAddress);
        client.documentExpiresAt = expiresAt;
        return client;
    }

    /** The app's document read again: its name and addresses as it says now. */
    public void documentRead(String clientName, List<String> redirectUris, Instant expiresAt) {
        this.clientName = clientName;
        this.redirectUris = String.join("\n", redirectUris);
        this.documentExpiresAt = expiresAt;
    }

    @PrePersist
    protected void onCreate() {
        var now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getClientId() { return clientId; }
    public String getClientName() { return clientName; }
    public List<String> getRedirectUris() { return List.of(redirectUris.split("\n")); }
    public String getIpAddress() { return ipAddress; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public boolean hasWritten() { return written; }
    public Instant getDocumentExpiresAt() { return documentExpiresAt; }
}
