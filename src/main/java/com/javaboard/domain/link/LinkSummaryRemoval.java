package com.javaboard.domain.link;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** A link whose summary the post's author took off the post (V188 {@code link_summary_removals}): it shows its address there. */
@Entity
@Table(name = "link_summary_removals",
        uniqueConstraints = @UniqueConstraint(name = "uk_link_summary_removals", columnNames = {"article_id", "address_key"}))
public class LinkSummaryRemoval {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "article_id", nullable = false, updatable = false)
    private Long articleId;

    @Column(name = "address_key", nullable = false, updatable = false, length = 64)
    private String addressKey;

    protected LinkSummaryRemoval() {
    }

    public LinkSummaryRemoval(Long articleId, String addressKey) {
        this.articleId = articleId;
        this.addressKey = addressKey;
    }

    public String getAddressKey() { return addressKey; }
}
