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

/**
 * A link and a post it stands in (V207 {@code post_links}), for "오늘의 링크". Only links of open posts where every member may read
 * are here, without those whose summary the author took off; {@link LinkSummary} with the same key says what it leads to.
 */
@Entity
@Table(name = "post_links", indexes = {@Index(name = "idx_post_links_listed", columnList = "listed_at, id"),
        @Index(name = "idx_post_links_address", columnList = "address_key, id")},
        uniqueConstraints = @UniqueConstraint(name = "uk_post_links_article_address", columnNames = {"article_id", "address_key"}))
public class PostLink {

    public static final int MAX_ADDRESS = 2_000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "article_id", nullable = false, updatable = false)
    private Long articleId;

    @Column(name = "board_id", nullable = false, updatable = false)
    private Long boardId;

    @Column(name = "address_key", nullable = false, updatable = false, length = 64)
    private String addressKey;

    /** The link as the member wrote it. */
    @Column(nullable = false, updatable = false, length = MAX_ADDRESS)
    private String address;

    /** The site it leads to, lower case, for sites an administrator leaves out. */
    @Column(nullable = false, updatable = false)
    private String host;

    /** When it was posted: the day it belongs to. */
    @Column(name = "listed_at", nullable = false, updatable = false)
    private Instant listedAt;

    protected PostLink() {
    }

    public PostLink(Long articleId, Long boardId, String addressKey, String address, String host, Instant listedAt) {
        this.articleId = articleId;
        this.boardId = boardId;
        this.addressKey = addressKey;
        this.address = address;
        this.host = host;
        this.listedAt = listedAt;
    }

    public Long getId() { return id; }
    public Long getArticleId() { return articleId; }
    public Long getBoardId() { return boardId; }
    public String getAddressKey() { return addressKey; }
    public String getAddress() { return address; }
    public String getHost() { return host; }
    public Instant getListedAt() { return listedAt; }
}
