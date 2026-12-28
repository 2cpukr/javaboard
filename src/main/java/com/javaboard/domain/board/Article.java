package com.javaboard.domain.board;

import com.javaboard.domain.member.User;
import jakarta.persistence.*;
import org.hibernate.annotations.DynamicUpdate;
import java.time.Instant;

/**
 * A post on a {@link Board} ({@code articles}), or a reply to one. Posts of one thread share {@code thread_no} (the
 * negated id of its first post) and are ordered by {@code reply_path} ({@link ReplyPath}); a board's list is ordered
 * by both, ascending. The author is {@code null} once the member is purged. Saved with only the changed columns
 * ({@link DynamicUpdate}), like {@link User}: votes, views and comments are counted by direct updates, and saving the
 * post must never write back an older copy of them.
 */
@Entity
@DynamicUpdate
@Table(name = "articles")
public class Article implements ArticleHead {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "board_id", nullable = false)
    private Board board;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "author_id")
    private User author;

    @Column(name = "thread_no", nullable = false)
    private Long threadNo;

    @Column(name = "reply_path", nullable = false, length = 20)
    private String replyPath = ReplyPath.ROOT;

    @Column(name = "is_notice", nullable = false)
    private Boolean notice = false;

    /** Shown at the top of the boards of its group or of every board (V68), from its start until its end. */
    @Enumerated(EnumType.STRING)
    @Column(name = "notice_scope", length = 10)
    private NoticeScope noticeScope;

    @Column(name = "notice_starts_at")
    private Instant noticeStartsAt;

    @Column(name = "notice_ends_at")
    private Instant noticeEndsAt;

    /** Who made it a group or site-wide notice (a site-wide one reaches what they may reach). */
    @Column(name = "notice_by_id")
    private Long noticeById;

    /** Seen only by its author, administrators and board managers (V39). */
    @Column(name = "is_secret", nullable = false)
    private Boolean secret = false;

    /** Its author made it secret on a board that keeps such posts open to who commented on them (V178). */
    @org.hibernate.annotations.ColumnDefault("false")
    @Column(name = "secret_shared", nullable = false)
    private Boolean secretShared = false;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Enumerated(EnumType.STRING)
    @Column(name = "content_format", nullable = false, length = 10)
    private ContentFormat contentFormat = ContentFormat.TEXT;

    @Column(name = "content_doc", columnDefinition = "TEXT")
    private String contentDoc;

    /** Values its board skin keeps in the spare columns (V44); see {@link ArticleExtras}. */
    @Embedded
    private ArticleExtras extras = ArticleExtras.empty();

    /** Its {@link BoardCategory} (V119); a reply has its first post's. */
    @Column(name = "category_id")
    private Long categoryId;

    /** Has a picture in its text or its files (V132, {@code ArticlePhotos}). */
    @org.hibernate.annotations.ColumnDefault("false")
    @Column(name = "has_photo", nullable = false)
    private Boolean photo = false;

    /** The AI app ({@code mcp_clients}) it was written with (V159), or null. For the system's records only: never shown to members. */
    @Column(name = "mcp_client_id", updatable = false)
    private Long mcpClientId;

    @Column(name = "view_count", nullable = false)
    private Integer viewCount = 0;

    @Column(name = "recommend_count", nullable = false)
    private Integer recommendCount = 0;

    @Column(name = "disrecommend_count", nullable = false)
    private Integer disrecommendCount = 0;

    /** Comments that are not deleted (V57); changed only by {@code ArticleRepository} updates, never by saving the post. */
    @org.hibernate.annotations.ColumnDefault("0")
    @Column(name = "comment_count", nullable = false, updatable = false)
    private Integer commentCount = 0;

    /** Who closed its comments (V179), {@code null} while they are open. */
    @Enumerated(EnumType.STRING)
    @Column(name = "comments_closed", length = 10)
    private CommentsClosed commentsClosed;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** The change being saved is no edit: a copy keeps the original's times, a chosen answer the question's. */
    @Transient
    private boolean keepTimes;

    protected Article() {
    }

    /** A first post. Its thread number is the negated id, known only once saved: see {@link #startThread()}. */
    public static Article post(Board board, User author, String title, String content, boolean notice) {
        var article = new Article(board, author, title, content);
        article.threadNo = 0L;
        article.notice = notice;
        return article;
    }

    /** A reply placed at {@code replyPath} in the thread of {@code parent}. */
    public static Article reply(Article parent, User author, String title, String content, String replyPath) {
        var article = new Article(parent.board, author, title, content);
        article.threadNo = parent.threadNo;
        article.replyPath = replyPath;
        return article;
    }

    /**
     * A copy of {@code source} on {@code board} as a new first post (a board manager copying or moving it): the same
     * author, text, times, views and vote counts, never a notice. The skin's values go along only when both boards use
     * the same skin (another skin reads the spare columns differently). Its thread number is set by {@link #startThread()}.
     */
    public static Article copyOf(Article source, Board board) {
        var article = new Article(board, source.author, source.title, source.content);
        article.threadNo = 0L;
        article.contentFormat = source.contentFormat;
        article.contentDoc = source.contentDoc;
        article.viewCount = source.viewCount;
        article.recommendCount = source.recommendCount;
        article.disrecommendCount = source.disrecommendCount;
        article.secret = source.secret;
        article.secretShared = source.secretShared;
        article.photo = source.photo;
        article.commentsClosed = source.commentsClosed;
        article.mcpClientId = source.mcpClientId;
        article.extras = source.board.getSkin().equals(board.getSkin()) ? source.getExtras() : ArticleExtras.empty();
        article.createdAt = source.createdAt;
        article.updatedAt = source.updatedAt;
        article.keepTimes = true;
        return article;
    }

    private Article(Board board, User author, String title, String content) {
        this.board = board;
        this.author = author;
        this.title = title;
        this.content = content;
    }

    /** Gives a saved first post its thread number. */
    public void startThread() {
        threadNo = -id;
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
        if (!keepTimes) {
            updatedAt = Instant.now();
        }
    }

    public void edit(String title, String content) {
        this.title = title;
        this.content = content;
    }

    /**
     * Sets how its text was written: plain text ({@code doc} null) or the web editor's document, already checked and
     * rewritten by the server, with {@code content} as its plain text.
     */
    public void useFormat(ContentFormat format, String doc) {
        this.contentFormat = format == null ? ContentFormat.TEXT : format;
        this.contentDoc = this.contentFormat == ContentFormat.RICH ? doc : null;
    }

    /** The values its board skin keeps; empty values when none. */
    public ArticleExtras getExtras() {
        return extras == null ? ArticleExtras.empty() : extras;
    }

    /** Sets the values its board skin checked. */
    public void useExtras(ArticleExtras extras) {
        this.extras = extras;
    }

    /** Sets values its board skin keeps by itself (a question's chosen answer): the post was not edited, so its time stays. */
    public void noteExtras(ArticleExtras extras) {
        this.extras = extras;
        this.keepTimes = true;
    }

    /** Files it under a category of its board ({@code null}: none). */
    public void useCategory(Long categoryId) {
        this.categoryId = categoryId;
    }

    public Long getCategoryId() { return categoryId; }

    /** Keeps whether it has a picture, for its board's "사진 글만" list. */
    public void markPhoto(boolean photo) {
        this.photo = photo;
    }

    /** Keeps the AI app a new post is written with ({@code null}: none). */
    public void writtenWith(Long mcpClientId) {
        this.mcpClientId = mcpClientId;
    }

    public Long getMcpClientId() { return mcpClientId; }

    public void markNotice(boolean notice) {
        this.notice = notice && isFirstPost();
    }

    public boolean isFirstPost() {
        return ReplyPath.ROOT.equals(replyPath);
    }

    public Long getId() { return id; }
    public Board getBoard() { return board; }
    public User getAuthor() { return author; }
    @Override public Long getThreadNo() { return threadNo; }
    public String getReplyPath() { return replyPath; }
    public int getDepth() { return ReplyPath.depth(replyPath); }
    public boolean isNotice() { return Boolean.TRUE.equals(notice); }
    public NoticeScope getNoticeScope() { return noticeScope; }
    public Instant getNoticeStartsAt() { return noticeStartsAt; }
    public Instant getNoticeEndsAt() { return noticeEndsAt; }
    public boolean isSecret() { return Boolean.TRUE.equals(secret); }

    /** Makes the post secret or not (its author on a board that lets them choose, or a board manager). */
    public void markSecret(boolean secret) {
        this.secret = secret;
        this.secretShared = secret && isSecretShared();
    }

    @Override public boolean isSecretShared() { return Boolean.TRUE.equals(secretShared); }

    /**
     * Its author's choice: a post made secret now stays open to who commented on it where {@code shared}
     * ({@link Board#sharesSecretPosts()}); one that was secret already keeps who sees it.
     */
    public void chooseSecret(boolean secret, boolean shared) {
        if (secret && !isSecret()) {
            this.secretShared = shared;
        }
        markSecret(secret);
    }
    public String getTitle() { return title; }
    public String getContent() { return content; }
    /** The author's user id, {@code null} once the author is purged. */
    public Long getAuthorId() { return author == null ? null : author.getId(); }
    public ContentFormat getContentFormat() { return contentFormat; }
    /** The web editor's document (JSON) of a {@link ContentFormat#RICH} post, otherwise {@code null}. */
    public String getContentDoc() { return contentDoc; }
    public int getViewCount() { return viewCount; }
    public int getRecommendCount() { return recommendCount; }
    public int getDisrecommendCount() { return disrecommendCount; }
    public int getCommentCount() { return commentCount; }
    @Override public CommentsClosed getCommentsClosed() { return commentsClosed; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
