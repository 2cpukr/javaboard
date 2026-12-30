package com.javaboard.domain.board;

import com.javaboard.domain.member.User;
import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.DynamicUpdate;
import java.time.Instant;

/**
 * A comment on an {@link Article} ({@code article_comments}), or a reply to one: two levels only, so a reply to a
 * reply joins the same comment. A comment deleted while it has replies stays {@link #isDeleted() deleted} with its
 * text cleared. The author is {@code null} once the member is purged,
 * and for a comment of the site's own ({@link #getSiteWriter()}). Saved with only the changed columns, like
 * {@link Article}: an edit must never write back an older copy of the secret mark or the deleted state.
 */
@Entity
@DynamicUpdate
@Table(name = "article_comments")
public class ArticleComment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "article_id", nullable = false)
    private Article article;

    /** The post's board (V25): the tables of posts are partitioned by board on PostgreSQL. */
    @Column(name = "board_id", nullable = false, updatable = false)
    private Long boardId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    private ArticleComment parent;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "author_id")
    private User author;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    /** Seen only by its author, administrators and board managers (V39), and by the two below. */
    @Column(name = "is_secret", nullable = false)
    private Boolean secret = false;

    /** The post's author, who also sees it while secret (V177); null where the board did not share secret comments when it was written. */
    @Column(name = "secret_writer_id")
    private Long secretWriterId;

    /** Whoever this reply answers, who also sees it while secret (V177); null as above and for a comment on the post. */
    @Column(name = "secret_to_id")
    private Long secretToId;

    @Column(name = "is_deleted", nullable = false)
    private Boolean deleted = false;

    /** The site's note on a copied or moved post (V116), not a comment or an answer of the member it is by. */
    @ColumnDefault("false")
    @Column(name = "is_note", nullable = false)
    private Boolean note = false;

    /** Its photo ({@link CommentImage}), or null. A comment has a photo or a video link, not both. */
    @Column(name = "image_id")
    private Long imageId;

    /** Its video link as written back by {@code VideoLink}, or null. */
    @Column(name = "video_url", length = 300)
    private String videoUrl;

    /** The AI app ({@code mcp_clients}) it was written with (V159), or null. For the system's records only: never shown to members. */
    @Column(name = "mcp_client_id", updatable = false)
    private Long mcpClientId;

    /** What of the site's own wrote it (V181, {@code SiteCommentWriter.key()}, e.g. the comment bot); null for a member's. */
    @Column(name = "site_writer", length = 30, updatable = false)
    private String siteWriter;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ArticleComment() {
    }

    private ArticleComment(Article article, ArticleComment parent, User author, String content) {
        this.article = article;
        this.boardId = article.getBoard().getId();
        this.parent = parent;
        this.author = author;
        this.content = content;
    }

    /** A comment on the post. */
    public static ArticleComment on(Article article, User author, String content) {
        return new ArticleComment(article, null, author, content);
    }

    /** A comment on the post by the site itself, without a member ({@code SiteCommentWriter}). */
    public static ArticleComment bySite(Article article, String siteWriter, String content) {
        var comment = on(article, null, content);
        comment.siteWriter = siteWriter;
        return comment;
    }

    /** The site's note on the post ({@link #isNote()}), under the name of the board manager whose doing it tells of. */
    public static ArticleComment note(Article article, User manager, String content) {
        var note = on(article, manager, content);
        note.note = true;
        return note;
    }

    /** A reply under {@code to}'s comment (under {@code to} itself, or under its parent when {@code to} is a reply). */
    public static ArticleComment replyTo(ArticleComment to, User author, String content) {
        return new ArticleComment(to.article, to.parent == null ? to : to.parent, author, content);
    }

    /**
     * A copy of this comment on {@code article} (a copied or moved post), under {@code parent} (the copy of its parent):
     * the same author, text, deleted state and times.
     */
    public ArticleComment copyTo(Article article, ArticleComment parent) {
        var copy = new ArticleComment(article, parent, author, content);
        copy.deleted = deleted;
        copy.videoUrl = videoUrl;
        copy.secret = secret;
        copy.secretWriterId = secretWriterId;
        copy.secretToId = secretToId;
        copy.note = note;
        copy.mcpClientId = mcpClientId;
        copy.siteWriter = siteWriter;
        copy.createdAt = createdAt;
        copy.updatedAt = updatedAt;
        return copy;
    }

    /** Now, unless it is a copy keeping the original's times. */
    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = updatedAt = Instant.now();
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    /** The author's own words from now on, also when it was the site's note. */
    public void edit(String content) {
        this.content = content;
        this.note = false;
    }

    /** Deleted while replies hang under it: the row stays, its text, photo and video link do not. */
    public void markDeleted() {
        this.deleted = true;
        this.content = "";
        this.imageId = null;
        this.videoUrl = null;
    }

    /** Puts its photo or video link on a new comment (or a copy's photo on a copied one). */
    public void attach(Long imageId, String videoUrl) {
        this.imageId = imageId;
        this.videoUrl = videoUrl;
    }

    /** Keeps the AI app a new comment is written with ({@code null}: none). */
    public void writtenWith(Long mcpClientId) {
        this.mcpClientId = mcpClientId;
    }

    public Long getMcpClientId() { return mcpClientId; }

    public boolean isWrittenBy(Long userId) {
        return author != null && author.getId().equals(userId);
    }

    public Long getId() { return id; }
    public Article getArticle() { return article; }
    public ArticleComment getParent() { return parent; }
    /** The comment this one replies to, or {@code null} for a comment on the post (reads no row). */
    public Long getParentId() { return parent == null ? null : parent.getId(); }
    public User getAuthor() { return author; }
    public Long getAuthorId() { return author == null ? null : author.getId(); }
    public String getContent() { return content; }
    public boolean isDeleted() { return Boolean.TRUE.equals(deleted); }
    public boolean isSecret() { return Boolean.TRUE.equals(secret); }
    /** Whether it is the site's note on a copied or moved post: left out where others' comments or answers count. */
    public boolean isNote() { return Boolean.TRUE.equals(note); }

    public String getSiteWriter() { return siteWriter; }

    /** Whether the post's comment count has it: not deleted, and not the site's own. The queries say the same. */
    public boolean isCounted() { return !deleted && siteWriter == null; }

    public Long getImageId() { return imageId; }
    public String getVideoUrl() { return videoUrl; }

    /** Makes the comment secret or not (its author on a board that lets them choose, or a board manager). */
    public void markSecret(boolean secret) {
        this.secret = secret;
    }

    /** Notes on a new comment who else sees it while it is secret: the post's author and whoever a reply answers. */
    public void shareSecret(Long writerId, Long toId) {
        this.secretWriterId = writerId;
        this.secretToId = toId;
    }

    /** Whether this member sees it while secret, as the post's author or as whom it answers. */
    public boolean isSharedWith(Long userId) {
        return userId != null && (userId.equals(secretWriterId) || userId.equals(secretToId));
    }

    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
