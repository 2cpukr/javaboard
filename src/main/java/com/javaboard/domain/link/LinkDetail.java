package com.javaboard.domain.link;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.List;

/**
 * What an AI wrote at length in Korean about the foreign page behind a link (V193 {@code link_details}), apart from
 * {@link LinkSummary} since a post shows it only when somebody opens it. Without a detail the page could not be read.
 */
@Entity
@Table(name = "link_details", indexes = @Index(name = "idx_link_details_tried", columnList = "tried_at"),
        uniqueConstraints = @UniqueConstraint(name = "uk_link_details_address", columnNames = "address_key"))
public class LinkDetail {

    public static final int MAX_DETAIL = 4000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "address_key", nullable = false, updatable = false, length = 64)
    private String addressKey;

    @Column(length = MAX_DETAIL)
    private String detail;

    @Column(name = "tried_at", nullable = false)
    private Instant triedAt;

    protected LinkDetail() {
    }

    public LinkDetail(String addressKey) {
        this.addressKey = addressKey;
    }

    /** Notes a try; {@code lines} is empty when nothing can be shown. */
    public void tried(Instant at, List<String> lines) {
        this.triedAt = at;
        this.detail = lines.isEmpty() ? null : String.join("\n", lines);
    }

    /** One sentence a line; empty when the page could not be read. */
    public List<String> lines() {
        return detail == null ? List.of() : detail.lines().toList();
    }

    public Instant getTriedAt() { return triedAt; }
}
