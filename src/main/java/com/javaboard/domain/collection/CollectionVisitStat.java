package com.javaboard.domain.collection;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDate;

/** How often something happened on a collection on one day: a number only, never who it was. */
@Entity
@Table(name = "post_collection_visit_stats", uniqueConstraints = @UniqueConstraint(name = "uk_post_collection_visits",
        columnNames = {"collection_id", "stat_date", "kind", "article_id", "name"}))
public class CollectionVisitStat {

    /** What is counted; people once a day each, robots at every request. */
    public enum Kind {
        /** People on the collection or a post opened from it. */
        PEOPLE,
        /** The same people by the site they came from first that day ({@code name}: its host). */
        SOURCE,
        /** People who opened a post from the collection. */
        POST,
        /** Robots' requests ({@code name}: the robot). */
        BOT,
        /** Robots' requests of a post. */
        POST_BOT
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "collection_id", nullable = false, updatable = false)
    private Long collectionId;

    @Column(name = "stat_date", nullable = false, updatable = false)
    private LocalDate statDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 10)
    private Kind kind;

    @Column(nullable = false, updatable = false, length = 80)
    private String name;

    /** The post, 0 where the kind has none. */
    @Column(name = "article_id", nullable = false)
    private Long articleId;

    @Column(nullable = false)
    private Long visits;

    protected CollectionVisitStat() {
    }

    public CollectionVisitStat(Long collectionId, LocalDate statDate, Kind kind, String name, Long articleId, long visits) {
        this.collectionId = collectionId;
        this.statDate = statDate;
        this.kind = kind;
        this.name = name;
        this.articleId = articleId;
        this.visits = visits;
    }

    public Long getId() { return id; }
    public Long getCollectionId() { return collectionId; }
    public LocalDate getStatDate() { return statDate; }
    public Kind getKind() { return kind; }
    public String getName() { return name; }
    public Long getArticleId() { return articleId; }
    public Long getVisits() { return visits; }
}
