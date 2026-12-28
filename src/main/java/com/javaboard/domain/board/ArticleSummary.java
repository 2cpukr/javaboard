package com.javaboard.domain.board;

import com.javaboard.domain.member.User;
import jakarta.persistence.*;
import org.hibernate.annotations.Immutable;

import java.time.Instant;

/**
 * A post as lists read it: the columns of {@code articles} a row shows, without its text ({@code content},
 * {@code content_doc}), so a page of the list, the home page's newest posts and a member's posts never read the text
 * of the posts they list. Read-only; posts are written through {@link Article}.
 */
@Entity
@Immutable
@Table(name = "articles")
public class ArticleSummary implements ArticleHead {

    @Id
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "board_id", nullable = false, insertable = false, updatable = false)
    private Board board;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "author_id", insertable = false, updatable = false)
    private User author;

    @Column(name = "thread_no", nullable = false, insertable = false, updatable = false)
    private Long threadNo;

    @Column(name = "reply_path", nullable = false, length = 20, insertable = false, updatable = false)
    private String replyPath;

    @Column(name = "is_notice", nullable = false, insertable = false, updatable = false)
    private Boolean notice;

    @Enumerated(EnumType.STRING)
    @Column(name = "notice_scope", length = 10, insertable = false, updatable = false)
    private NoticeScope noticeScope;

    @Column(name = "notice_starts_at", insertable = false, updatable = false)
    private Instant noticeStartsAt;

    @Column(name = "notice_ends_at", insertable = false, updatable = false)
    private Instant noticeEndsAt;

    @Column(name = "notice_by_id", insertable = false, updatable = false)
    private Long noticeById;

    @Column(name = "is_secret", nullable = false, insertable = false, updatable = false)
    private Boolean secret;

    @Column(name = "secret_shared", nullable = false, insertable = false, updatable = false)
    private Boolean secretShared;

    @Column(nullable = false, length = 200, insertable = false, updatable = false)
    private String title;

    @Embedded
    private ArticleExtras extras;

    @Column(name = "category_id", insertable = false, updatable = false)
    private Long categoryId;

    @Column(name = "has_photo", nullable = false, insertable = false, updatable = false)
    private Boolean photo;

    @Column(name = "view_count", nullable = false, insertable = false, updatable = false)
    private Integer viewCount;

    @Column(name = "recommend_count", nullable = false, insertable = false, updatable = false)
    private Integer recommendCount;

    @Column(name = "disrecommend_count", nullable = false, insertable = false, updatable = false)
    private Integer disrecommendCount;

    @Column(name = "comment_count", nullable = false, insertable = false, updatable = false)
    private Integer commentCount;

    @Enumerated(EnumType.STRING)
    @Column(name = "comments_closed", length = 10, insertable = false, updatable = false)
    private CommentsClosed commentsClosed;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    /** Last edit of the post; making it a notice or secret is none. */
    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private Instant updatedAt;

    protected ArticleSummary() {
    }

    @Override public Long getId() { return id; }
    @Override public Board getBoard() { return board; }
    @Override public Long getAuthorId() { return author == null ? null : author.getId(); }
    @Override public Long getThreadNo() { return threadNo; }
    /** Not a reply. */
    public boolean isFirstPost() {
        return ReplyPath.ROOT.equals(replyPath);
    }

    public String getReplyPath() { return replyPath; }
    @Override public int getDepth() { return ReplyPath.depth(replyPath); }
    @Override public boolean isNotice() { return Boolean.TRUE.equals(notice); }
    public NoticeScope getNoticeScope() { return noticeScope; }
    public Instant getNoticeStartsAt() { return noticeStartsAt; }
    public Instant getNoticeEndsAt() { return noticeEndsAt; }
    public Long getNoticeById() { return noticeById; }
    @Override public boolean isSecret() { return Boolean.TRUE.equals(secret); }
    @Override public boolean isSecretShared() { return Boolean.TRUE.equals(secretShared); }
    @Override public String getTitle() { return title; }
    @Override public ArticleExtras getExtras() { return extras == null ? ArticleExtras.empty() : extras; }
    @Override public Long getCategoryId() { return categoryId; }
    /** Has a picture in its text or its files. */
    public boolean hasPhoto() { return Boolean.TRUE.equals(photo); }
    @Override public int getViewCount() { return viewCount; }
    @Override public int getRecommendCount() { return recommendCount; }
    @Override public int getDisrecommendCount() { return disrecommendCount; }
    @Override public int getCommentCount() { return commentCount; }
    @Override public CommentsClosed getCommentsClosed() { return commentsClosed; }
    @Override public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
