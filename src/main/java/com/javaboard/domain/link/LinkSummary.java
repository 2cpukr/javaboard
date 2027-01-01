package com.javaboard.domain.link;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import org.hibernate.annotations.DynamicUpdate;

import java.time.Instant;

/**
 * What an AI wrote about the page behind a link members posted (V188 {@code link_summaries}); with a source alone it is
 * somebody's post elsewhere, and with neither the page could not be read. The address itself is not kept, only its SHA-256.
 */
@Entity
@DynamicUpdate // A save of what was written never puts back an older count of opens.
@Table(name = "link_summaries", indexes = @Index(name = "idx_link_summaries_asked", columnList = "asked_at"),
        uniqueConstraints = @UniqueConstraint(name = "uk_link_summaries_address", columnNames = "address_key"))
public class LinkSummary {

    public static final int MAX_SOURCE = 60;
    public static final int MAX_TITLE = 150;
    public static final int MAX_SUMMARY = 200;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "address_key", nullable = false, updatable = false, length = 64)
    private String addressKey;

    @Column(length = 100)
    private String source;

    @Column(length = 300)
    private String title;

    @Column(length = 500)
    private String summary;

    /** The page is not in Korean, so it can be opened for more in Korean ({@link LinkDetail}). */
    @Column(name = "foreign_page", nullable = false)
    private boolean foreignPage;

    @Column(name = "tried_at", nullable = false)
    private Instant triedAt;

    @Column(name = "asked_at")
    private Instant askedAt;

    /** How often it was opened, once a day per browser (service/linksummary/LinkOpens adds them in the database). */
    @Column(nullable = false)
    private long opens;

    protected LinkSummary() {
    }

    public LinkSummary(String addressKey) {
        this.addressKey = addressKey;
    }

    /** Notes a try; {@code askedAt} is {@code null} when the AI was not asked, {@code source} and
     * {@code title} when nothing can be shown. */
    public void tried(Instant at, Instant askedAt, boolean foreignPage, String source, String title, String summary) {
        this.triedAt = at;
        this.askedAt = askedAt;
        this.foreignPage = foreignPage;
        this.source = source;
        this.title = title;
        this.summary = summary;
    }

    /**
     * Takes what the AI told of the page away; where it is from and its title stay. The link counts as {@link #written}, so
     * no AI is asked about it again.
     */
    public void removeSummary() {
        this.summary = null;
        this.foreignPage = false;
    }

    /** Whether there is something to show. */
    public boolean written() {
        return title != null || source != null;
    }

    public Long getId() { return id; }
    public long getOpens() { return opens; }
    public String getAddressKey() { return addressKey; }
    public String getSource() { return source; }
    public String getTitle() { return title; }
    public String getSummary() { return summary; }
    public boolean isForeignPage() { return foreignPage; }
    public Instant getTriedAt() { return triedAt; }
}
