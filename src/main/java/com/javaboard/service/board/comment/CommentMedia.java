package com.javaboard.service.board.comment;

import com.javaboard.service.board.ArticleDeletingEvent;
import com.javaboard.service.board.ArticleReading;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.SecretAccess;
import com.javaboard.domain.board.ArticleComment;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.board.CommentForm;
import com.javaboard.dto.board.VideoLink;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.service.storage.FileToSend;
import com.javaboard.service.video.TiktokShortLinks;
import com.javaboard.service.web.ProductLinks;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * What a comment carries besides its text: one photo or one video link ({@link VideoLink}),
 * each only where the board takes it (게시판 설정 "댓글에 넣기"; turning it off keeps what comments already have). A
 * photo ({@link CommentPhotoStore}) counts against the member's daily upload quota, is shown to those who may see its
 * comment, goes with its comment (deleted, or its post deleted) and is copied with it (a copied or moved post). Earns
 * no points of its own.
 */
@Service
public class CommentMedia {

    /** The form's fields a refusal names; shown on the form with what was typed. */
    static final Set<String> FIELDS = Set.of("photo", "videoUrl");

    private static final String NO_PHOTOS = "이 게시판 댓글에는 사진을 넣을 수 없습니다.";
    private static final String NO_VIDEOS = "이 게시판 댓글에는 동영상 링크를 넣을 수 없습니다.";

    private final CommentPhotoStore photos;
    private final ArticleCommentRepository comments;
    private final ArticleReading reading;
    private final VisitorComments visitors;
    private final TiktokShortLinks tiktok;
    private final ProductLinks products;

    public CommentMedia(CommentPhotoStore photos, ArticleCommentRepository comments, ArticleReading reading,
                        VisitorComments visitors, TiktokShortLinks tiktok, ProductLinks products) {
        this.products = products;
        this.tiktok = tiktok;
        this.visitors = visitors;
        this.photos = photos;
        this.comments = comments;
        this.reading = reading;
    }

    /** Whether a refusal belongs on the comment form (a photo or video link the board or the rules refused). */
    public static boolean shownOnForm(BusinessException error) {
        return error.getField() != null && FIELDS.contains(error.getField());
    }

    /**
     * Turns TikTok's short address on the form into the video's own, where the board takes video links; refused with the
     * reason when no video is found, and affiliate links in its text into the product's ({@link ProductLinks}). Asks those
     * sites, so call it before the transaction that saves the comment.
     */
    public void readShortLinks(Board board, CommentForm form) {
        if (board.allowsCommentVideos() && VideoLink.shortAddress(form.getVideoUrl()).isPresent()) {
            form.setVideoUrl(tiktok.video(form.getVideoUrl(), "videoUrl").url());
        }
        products.replaceIn(form);
    }

    /** Puts the form's photo or video link (the form allows one at most) on a new comment. */
    void attach(Board board, Long memberId, CommentForm form, ArticleComment comment) {
        if (form.hasPhoto()) {
            require(board.allowsCommentPhotos(), "photo", NO_PHOTOS);
            comment.attach(photos.store(board, memberId, form.getPhoto()), null);
        } else {
            require(form.getVideoUrl() == null || board.allowsCommentVideos(), "videoUrl", NO_VIDEOS);
            form.video().ifPresent(video -> comment.attach(null, video.url()));
        }
    }

    /**
     * Takes the photo or video link off an edited comment or puts a new one on it, as the form says; a form that says
     * nothing of them leaves both. One of the other kind goes in only once the old one is taken off (a comment has one
     * thing). Gives the photo the comment no longer points at, for {@link #drop} once the comment is saved, or null.
     * Taking off works also where the board takes no new ones.
     */
    Long edit(Board board, Long memberId, CommentForm form, ArticleComment comment) {
        var before = comment.getImageId();
        var photo = form.isRemovePhoto() ? null : before;
        var video = form.isRemoveVideo() ? null : comment.getVideoUrl();
        if (form.hasPhoto()) {
            require(board.allowsCommentPhotos(), "photo", NO_PHOTOS);
            require(video == null, "photo", "동영상 링크가 있는 댓글에는 사진을 넣을 수 없습니다.");
            photo = photos.store(board, memberId, form.getPhoto());
        } else if (form.getVideoUrl() != null) {
            require(board.allowsCommentVideos(), "videoUrl", NO_VIDEOS);
            require(photo == null, "videoUrl", "사진이 있는 댓글에는 동영상 링크를 넣을 수 없습니다.");
            video = form.video().map(VideoLink::url).orElse(video);
        }
        comment.attach(photo, video);
        return Objects.equals(before, photo) ? null : before;
    }

    /** Deletes a photo no comment points at any more. */
    void drop(Long imageId) {
        if (imageId != null) {
            photos.delete(List.of(imageId));
        }
    }

    /** A copy of a comment's photo for its copy; null when it has none or its file is missing. */
    public Long duplicate(Long imageId, int imageWidth) {
        return imageId == null ? null : photos.duplicate(imageId, imageWidth);
    }

    /**
     * A comment's photo, to those who may open the post ({@link ArticleReading#openCommentPicture}) and see the comment (a secret
     * comment's only to its author and moderators; none to visitors where comments are for members); its small copy when {@code small}.
     */
    @Transactional
    public FileToSend send(Board board, Long articleId, Long imageId, boolean small, Long viewerId,
                           BoardPermissions permissions) {
        var name = open(board, articleId, imageId, viewerId, permissions);
        return photos.send(imageId, small, name).orElseThrow(CommentMedia::missing);
    }

    /**
     * A comment's photo as it was uploaded, where the board offers originals ("원본 보기 허용"), to those of {@link #send} who may
     * download there, like the pictures of the post. Neither recorded nor counted against a day's downloads.
     */
    @Transactional
    public FileToSend original(Board board, Long articleId, Long imageId, Long viewerId, BoardPermissions permissions) {
        if (!board.getAttachments().originalView()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "이 게시판은 원본 보기를 제공하지 않습니다.");
        }
        BoardAccess.require(permissions.download(), "이 게시판의 원본 사진을 볼 권한이 없습니다.");
        var name = open(board, articleId, imageId, viewerId, permissions);
        return photos.original(imageId, name).orElseThrow(CommentMedia::missing);
    }

    /** Opens the photo to a viewer who may see it: the name it is sent as. */
    private String open(Board board, Long articleId, Long imageId, Long viewerId, BoardPermissions permissions) {
        if (viewerId == null && !permissions.moderate() && visitors.hides(board, articleId)) {
            throw missing();
        }
        reading.openCommentPicture(board, articleId, viewerId, permissions);
        return comments.findWithImage(board.getId(), articleId, imageId)
                .filter(found -> !found.isDeleted())
                .filter(found -> SecretAccess.sees(found, viewerId, permissions.moderate()))
                .map(comment -> "comment-" + comment.getId())
                .orElseThrow(CommentMedia::missing);
    }

    /** A post's comments go with it: their photos first. */
    @EventListener
    public void onArticleDeleting(ArticleDeletingEvent event) {
        var gone = comments.findImageIdsOf(event.boardId(), event.articleId());
        if (!gone.isEmpty()) {
            comments.clearImagesOf(event.boardId(), event.articleId());
            photos.delete(gone);
        }
    }

    private static void require(boolean allowed, String field, String message) {
        if (!allowed) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, field, message);
        }
    }

    private static BusinessException missing() {
        return new BusinessException(HttpStatus.NOT_FOUND, "사진을 찾을 수 없습니다.");
    }
}
