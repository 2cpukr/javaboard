package com.javaboard.domain.board;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * One board ({@code boards}) in a {@link BoardGroup}. The code (the board's address, {@code /boards/<code>}) is
 * fixed once created. Who may read, write, reply, comment or manage is set in {@code acl_policies} as resource
 * {@code BOARD} + id; while the board has no rules of its own it follows its group's.
 */
@Entity
@Table(name = "boards")
public class Board {

    public static final int DEFAULT_CLOSE_COMMENTS_FROM = 10;
    public static final int DEFAULT_DELETE_LOCK_COMMENTS = 1;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "board_group_id", nullable = false)
    private BoardGroup group;

    @Column(nullable = false, unique = true, length = 30)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 255)
    private String description;

    @Column(name = "page_rows", nullable = false)
    private Integer pageRows = 20;

    @Enumerated(EnumType.STRING)
    @Column(name = "deleted_comment_display", nullable = false, length = 20)
    private DeletedCommentDisplay deletedCommentDisplay = DeletedCommentDisplay.SHOW_TEXT;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder = 0;

    @Column(name = "is_active", nullable = false)
    private Boolean active = true;

    @Column(name = "use_recommend", nullable = false)
    private Boolean useRecommend = false;

    @Column(name = "use_disrecommend", nullable = false)
    private Boolean useDisrecommend = false;

    @Column(name = "show_votes_in_list", nullable = false)
    private Boolean showVotesInList = false;

    @Column(name = "use_report", nullable = false)
    private Boolean useReport = false;

    @Column(name = "use_scrap", nullable = false)
    private Boolean useScrap = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "secret_mode", nullable = false, length = 10)
    private SecretMode secretMode = SecretMode.OFF;

    @Enumerated(EnumType.STRING)
    @Column(name = "list_scope", nullable = false, length = 10)
    private ListScope listScope = ListScope.ALL;

    @Column(name = "use_poll", nullable = false)
    private Boolean usePoll = false;

    /** AI apps may read it through the MCP connector (V63), still only what the reader may read on the web. */
    @Column(name = "mcp_open", nullable = false)
    private Boolean mcpOpen = true;

    /** AI apps may also write here for a member who lets them (V160), where the member may write on the web. */
    @org.hibernate.annotations.ColumnDefault("false")
    @Column(name = "mcp_writable", nullable = false)
    private Boolean mcpWritable = false;

    /** Lists the site-wide notices above its own (V68). */
    @org.hibernate.annotations.ColumnDefault("true")
    @Column(name = "show_global_notices", nullable = false)
    private Boolean showGlobalNotices = true;

    /** Authors may add a giveaway (추첨) to their posts (V77); existing ones stay when switched off. */
    @org.hibernate.annotations.ColumnDefault("false")
    @Column(name = "use_giveaway", nullable = false)
    private Boolean useGiveaway = false;

    /** Whether posts have a category (V119, {@link BoardCategory}). */
    @Enumerated(EnumType.STRING)
    @org.hibernate.annotations.ColumnDefault("'OFF'")
    @Column(name = "category_mode", nullable = false, length = 10)
    private CategoryMode categoryMode = CategoryMode.OFF;

    @Column(name = "list_under_post", nullable = false)
    private Boolean listUnderPost = false;

    /** The list offers "사진 글만" (게시판 설정 "사진 글만 보기", V132). */
    @org.hibernate.annotations.ColumnDefault("false")
    @Column(name = "photo_filter", nullable = false)
    private Boolean photoFilter = false;

    /** An AI looks for advertisements among its new posts (게시판 설정 "AI로 광고 글 찾기", V190). */
    @org.hibernate.annotations.ColumnDefault("false")
    @Column(name = "find_ads", nullable = false)
    private Boolean findAds = false;

    /** New secret comments are also for the post's author and whoever a reply answers (게시판 설정 "비밀 댓글을 볼 수 있는 사람", V177). */
    @org.hibernate.annotations.ColumnDefault("false")
    @Column(name = "secret_comments_shared", nullable = false)
    private Boolean secretCommentsShared = false;

    /** A post its author makes secret stays open to who commented on it (게시판 설정 "비밀글을 볼 수 있는 사람", V178). */
    @org.hibernate.annotations.ColumnDefault("false")
    @Column(name = "secret_posts_shared", nullable = false)
    private Boolean secretPostsShared = false;

    /** With this many comments (or replies) of others, authors no longer edit their post (V201); 0 for never. */
    @org.hibernate.annotations.ColumnDefault("0")
    @Column(name = "edit_lock_comments", nullable = false)
    private Integer editLockComments = 0;

    /** With this many comments of others, authors no longer delete their post (V201); 0 for never. */
    @org.hibernate.annotations.ColumnDefault("1")
    @Column(name = "delete_lock_comments", nullable = false)
    private Integer deleteLockComments = DEFAULT_DELETE_LOCK_COMMENTS;

    /** Authors may close the comments of their own posts (게시판 설정 "글쓴이가 댓글 닫기", V179); moderators always may. */
    @org.hibernate.annotations.ColumnDefault("false")
    @Column(name = "author_closes_comments", nullable = false)
    private Boolean authorClosesComments = false;

    /** How many comments of others a post needs before its author may close them; 0 for any. */
    @org.hibernate.annotations.ColumnDefault("10")
    @Column(name = "close_comments_from", nullable = false)
    private Integer closeCommentsFrom = DEFAULT_CLOSE_COMMENTS_FROM;

    /** Members may put one photo in a comment (게시판 설정 "댓글에 넣기"). */
    @Column(name = "comment_photos", nullable = false)
    private Boolean commentPhotos = false;

    /** Members may put one video link (YouTube, TikTok, Instagram Reels) in a comment. */
    @Column(name = "comment_videos", nullable = false)
    private Boolean commentVideos = false;

    /** Members may put their posts here in their 내 글 모음 (V127); switched off, every collection leaves them out. */
    @org.hibernate.annotations.ColumnDefault("false")
    @Column(name = "use_collection", nullable = false)
    private Boolean useCollection = false;

    @Column(name = "use_attachment", nullable = false)
    private Boolean useAttachment = false;

    @Column(name = "attachment_max_count", nullable = false)
    private Integer attachmentMaxCount = 5;

    @Column(name = "attachment_max_kb", nullable = false)
    private Integer attachmentMaxKb = 5120;

    @Column(name = "attachment_extensions", nullable = false, length = 500)
    private String attachmentExtensions = "";

    @Column(name = "attachment_images_only", nullable = false)
    private Boolean attachmentImagesOnly = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "attachment_image_position", nullable = false, length = 10)
    private ImagePosition attachmentImagePosition = ImagePosition.TOP;

    @Column(name = "attachment_image_width", nullable = false)
    private Integer attachmentImageWidth = 800;

    @Column(name = "attachment_original_view", nullable = false)
    private Boolean attachmentOriginalView = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "content_editor", nullable = false, length = 10)
    private ContentFormat contentEditor = ContentFormat.TEXT;

    @Column(name = "new_mark_hours", nullable = false)
    private Integer newMarkHours = NewMark.DEFAULT_HOURS;

    @Column(name = "popular_enabled", nullable = false)
    private Boolean popularEnabled = false;

    @Column(name = "popular_min_recommends", nullable = false)
    private Integer popularMinRecommends = 0;

    @Column(name = "popular_min_views", nullable = false)
    private Integer popularMinViews = 0;

    /** The built-in look of its list (V33), e.g. {@code basic} or {@code gallery}. */
    @Column(nullable = false, length = 30)
    private String skin = BoardSettings.DEFAULT_SKIN;

    /** Its settings for its skin (V44), written and checked by the skin; {@code null} for none. */
    @Column(name = "skin_options", columnDefinition = "TEXT")
    private String skinOptions;

    /** The text put into a new post's box while {@link #writeTemplateEnabled} (V45); {@code null} for none. */
    @Column(name = "write_template", columnDefinition = "TEXT")
    private String writeTemplate;

    /** The template's web editor document (V223), {@link #writeTemplate} being its text; {@code null} when plain text. */
    @Column(name = "write_template_doc", columnDefinition = "TEXT")
    private String writeTemplateDoc;

    @Column(name = "write_template_enabled", nullable = false)
    private Boolean writeTemplateEnabled = false;

    /** Administrators' text shown on its posts where {@link #postNoticePosition} says (V45); {@code null} for none. */
    @Column(name = "post_notice", columnDefinition = "TEXT")
    private String postNotice;

    /** The notice's web editor document (V223), {@link #postNotice} being its text; {@code null} when plain text. */
    @Column(name = "post_notice_doc", columnDefinition = "TEXT")
    private String postNoticeDoc;

    @Enumerated(EnumType.STRING)
    @Column(name = "post_notice_position", nullable = false, length = 10)
    private PostNoticePosition postNoticePosition = PostNoticePosition.NONE;

    /** The built-in look of its home page widget (V36), e.g. {@code basic} or {@code gallery}. */
    @Column(name = "latest_skin", nullable = false, length = 30)
    private String latestSkin = BoardSettings.DEFAULT_SKIN;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Board() {
    }

    public Board(BoardGroup group, String code, BoardSettings settings) {
        this.code = code;
        this.sortOrder = settings.sortOrder();
        change(group, settings);
    }

    @PrePersist
    protected void onCreate() {
        createdAt = updatedAt = Instant.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    /** Everything but the code, which never changes, and its place in the group ({@link #place}). */
    public void change(BoardGroup group, BoardSettings settings) {
        this.group = group;
        this.name = settings.name();
        this.description = settings.description();
        this.pageRows = settings.pageRows();
        this.deletedCommentDisplay = settings.deletedCommentDisplay();
        this.active = settings.active();
        this.useRecommend = settings.voting().recommend();
        this.useDisrecommend = settings.voting().disrecommend();
        this.showVotesInList = settings.voting().showInList();
        this.useReport = settings.reports();
        this.usePoll = settings.polls();
        this.useScrap = settings.scraps();
        this.secretMode = settings.secretMode();
        this.listScope = settings.listScope();
        var attachments = settings.attachments();
        this.useAttachment = attachments.enabled();
        this.attachmentMaxCount = attachments.maxCount();
        this.attachmentMaxKb = attachments.maxKb();
        this.attachmentExtensions = attachments.extensions();
        this.attachmentImagesOnly = attachments.imagesOnly();
        this.attachmentImagePosition = attachments.imagePosition();
        this.attachmentImageWidth = attachments.imageWidth();
        this.attachmentOriginalView = attachments.originalView();
        this.contentEditor = settings.editor().format();
        this.newMarkHours = settings.newMark().hours();
        this.skin = settings.skin();
        this.latestSkin = settings.latestSkin();
        this.popularEnabled = settings.popular().enabled();
        this.popularMinRecommends = settings.popular().minRecommends();
        this.popularMinViews = settings.popular().minViews();
    }

    public Long getId() { return id; }
    public String getSkin() { return skin; }
    public String getLatestSkin() { return latestSkin; }
    public String getSkinOptions() { return skinOptions; }
    /** Stores the skin's settings as the skin checked them ({@code null} for none). */
    public void useSkinOptions(String options) { this.skinOptions = options; }
    public String getWriteTemplate() { return writeTemplate; }
    public String getWriteTemplateDoc() { return writeTemplateDoc; }
    public boolean isWriteTemplateEnabled() { return Boolean.TRUE.equals(writeTemplateEnabled); }
    public String getPostNotice() { return postNotice; }
    public String getPostNoticeDoc() { return postNoticeDoc; }
    public PostNoticePosition getPostNoticePosition() {
        return postNoticePosition == null ? PostNoticePosition.NONE : postNoticePosition;
    }
    /** Stores the write template and post notice as checked ({@code null} text for none). */
    public void useWriteTexts(String template, String templateDoc, boolean templateEnabled, String notice, String noticeDoc,
                              PostNoticePosition position) {
        this.writeTemplate = template;
        this.writeTemplateDoc = templateDoc;
        this.writeTemplateEnabled = templateEnabled;
        this.postNotice = notice;
        this.postNoticeDoc = noticeDoc;
        this.postNoticePosition = position;
    }
    public BoardGroup getGroup() { return group; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public int getPageRows() { return pageRows; }
    public DeletedCommentDisplay getDeletedCommentDisplay() { return deletedCommentDisplay; }
    public int getSortOrder() { return sortOrder; }

    /** Its place within its group (written by the ▲▼ on the 게시판 그룹 screen, and at the end when it joins a group). */
    public void place(int sortOrder) {
        this.sortOrder = sortOrder;
    }
    public boolean isActive() { return Boolean.TRUE.equals(active); }
    public BoardVoting getVoting() {
        return new BoardVoting(Boolean.TRUE.equals(useRecommend), Boolean.TRUE.equals(useDisrecommend),
                Boolean.TRUE.equals(showVotesInList));
    }
    /** Members may report its posts and comments. */
    public boolean isReportable() { return Boolean.TRUE.equals(useReport); }
    /** Members may scrap its posts (existing scraps stay when it is switched off). */
    public boolean allowsScraps() { return Boolean.TRUE.equals(useScrap); }
    /** Whether its posts and comments may be secret. */
    public SecretMode getSecretMode() { return secretMode == null ? SecretMode.OFF : secretMode; }

    /** Whose posts it lists (1:1 문의 boards list only the viewer's own). */
    public ListScope getListScope() { return listScope == null ? ListScope.ALL : listScope; }
    /** Authors may add a poll to their posts (existing polls stay when it is switched off). */
    public boolean allowsPolls() { return Boolean.TRUE.equals(usePoll); }
    /** Its attachment rules (posts carry files only when {@code enabled}; existing files stay when switched off). */
    public BoardAttachments getAttachments() {
        return new BoardAttachments(Boolean.TRUE.equals(useAttachment), attachmentMaxCount, attachmentMaxKb,
                attachmentExtensions, Boolean.TRUE.equals(attachmentImagesOnly), attachmentImagePosition,
                attachmentImageWidth, Boolean.TRUE.equals(attachmentOriginalView));
    }
    /** Plain text or the web editor for post text. */
    public BoardEditor getEditor() {
        return new BoardEditor(contentEditor);
    }
    /** How long its posts and comments are marked new. */
    public NewMark getNewMark() {
        return new NewMark(newMarkHours);
    }
    /** Whether and when its posts become popular posts. */
    public BoardPopular getPopular() {
        return new BoardPopular(Boolean.TRUE.equals(popularEnabled), popularMinRecommends, popularMinViews);
    }
    /** Whether AI apps may read it through the MCP connector. */
    public boolean isMcpOpen() { return !Boolean.FALSE.equals(mcpOpen); }
    public void changeMcpOpen(boolean open) { this.mcpOpen = open; }
    public void changeMcpWritable(boolean writable) { this.mcpWritable = writable; }
    public boolean showsGlobalNotices() { return !Boolean.FALSE.equals(showGlobalNotices); }
    public void changeShowGlobalNotices(boolean show) { this.showGlobalNotices = show; }
    public boolean allowsGiveaways() { return Boolean.TRUE.equals(useGiveaway); }
    public void changeGiveaways(boolean allow) { this.useGiveaway = allow; }
    /** A post's page shows the board's list under it (게시판 설정 "글 아래 목록"). */
    public CategoryMode getCategoryMode() { return categoryMode; }
    public void changeCategoryMode(CategoryMode mode) { this.categoryMode = mode; }
    public boolean listsUnderPost() { return Boolean.TRUE.equals(listUnderPost); }
    public void changeListUnderPost(boolean show) { this.listUnderPost = show; }
    public boolean offersPhotoFilter() { return Boolean.TRUE.equals(photoFilter); }
    public void changePhotoFilter(boolean offer) { this.photoFilter = offer; }
    public boolean findsAds() { return Boolean.TRUE.equals(findAds); }
    public void changeFindAds(boolean find) { this.findAds = find; }
    public boolean sharesSecretComments() { return Boolean.TRUE.equals(secretCommentsShared); }
    /** For comments written from now on: who reads one is noted when it is written. */
    public void changeSecretCommentsShared(boolean shared) { this.secretCommentsShared = shared; }
    public boolean sharesSecretPosts() { return Boolean.TRUE.equals(secretPostsShared); }
    /** For posts made secret from now on: it is noted when their author makes them secret. */
    public void changeSecretPostsShared(boolean shared) { this.secretPostsShared = shared; }
    public int getEditLockComments() { return editLockComments; }
    public int getDeleteLockComments() { return deleteLockComments; }
    public void changeCommentLocks(int edit, int delete) {
        this.editLockComments = edit;
        this.deleteLockComments = delete;
    }
    public boolean letsAuthorsCloseComments() { return Boolean.TRUE.equals(authorClosesComments); }
    public int getCloseCommentsFrom() { return closeCommentsFrom; }
    public void changeAuthorClosesComments(boolean allow, int from) {
        this.authorClosesComments = allow;
        this.closeCommentsFrom = from;
    }
    public boolean allowsCommentPhotos() { return Boolean.TRUE.equals(commentPhotos); }
    public boolean allowsCollection() { return Boolean.TRUE.equals(useCollection); }
    public void changeCollection(boolean allow) { this.useCollection = allow; }
    public boolean allowsCommentVideos() { return Boolean.TRUE.equals(commentVideos); }
    /** What new comments may carry; comments that already have a photo or video keep it. */
    public void changeCommentMedia(boolean photos, boolean videos) {
        this.commentPhotos = photos;
        this.commentVideos = videos;
    }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
