package com.javaboard.dto.board;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.javaboard.dto.common.CoreAddress;
import com.javaboard.dto.common.VisibleText;
import com.javaboard.service.board.LongEnough;
import com.javaboard.service.board.MinimumLengths;
import com.javaboard.service.wordfilter.NoBannedWords;
import com.javaboard.dto.common.PlainText;
import com.javaboard.service.board.comment.CommentContentLimit;
import com.javaboard.service.board.WithinContentLimit;
import jakarta.validation.constraints.AssertTrue;
import org.springframework.web.multipart.MultipartFile;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.UnaryOperator;


/** The comment form under a post: a new comment, a reply ({@code parentId}) or an edit. */
public class CommentForm implements HoldsLinks {

    @VisibleText(message = "댓글 내용을 입력하세요.")
    @LongEnough(MinimumLengths.Kind.COMMENT)
    @WithinContentLimit(limit = CommentContentLimit.class)
    @PlainText(multiline = true, message = "댓글에 입력할 수 없는 문자(제어 문자)가 들어 있습니다.")
    @NoBannedWords
    private String content;

    private final Map<String, String> changedLinks = new LinkedHashMap<>();

    private Long parentId;

    /** Asked for by the author; counts only where the board lets authors choose ({@code SecretMode}). */
    private boolean secret;

    /**
     * A photo for a new comment or reply, or for an edited comment without one, where the board takes them (게시판 설정 "댓글에 넣기"). It is set from a
     * multipart part only ({@code AppCommentController}, the web form); JSON never binds it, so a JSON body that carries
     * a {@code photo} field is ignored rather than failing to convert into a file (what would be a 500).
     */
    @JsonIgnore
    private MultipartFile photo;

    /** Takes the photo off an edited comment; left out, the comment keeps it. */
    private boolean removePhoto;

    /** Takes the video link off an edited comment; left out, the comment keeps it. */
    private boolean removeVideo;

    /** A video link for a new comment or reply, or a new one for an edited comment ({@link VideoLink}), where the board takes them. */
    private String videoUrl;

    @AssertTrue(message = "사진과 동영상 링크는 함께 넣을 수 없습니다. 하나만 넣어 주세요.")
    public boolean isOneMedia() {
        return !hasPhoto() || !hasKnownVideo();
    }

    @AssertTrue(message = "유튜브(쇼츠 포함), 틱톡, 인스타그램 릴스 동영상 주소만 넣을 수 있습니다.")
    public boolean isKnownVideo() {
        return videoUrl == null || hasKnownVideo();
    }

    /** A video's address, or TikTok's short one (which {@code CommentMedia.readShortLinks} turns into the video's). */
    private boolean hasKnownVideo() {
        return VideoLink.parse(videoUrl).isPresent() || VideoLink.shortAddress(videoUrl).isPresent();
    }

    public boolean hasPhoto() { return photo != null && !photo.isEmpty(); }
    /** The video link, when one was given and is one of the sites'. */
    public java.util.Optional<VideoLink> video() { return VideoLink.parse(videoUrl); }

    public MultipartFile getPhoto() { return photo; }
    public void setPhoto(MultipartFile photo) { this.photo = photo; }
    public boolean isRemovePhoto() { return removePhoto; }
    public void setRemovePhoto(boolean removePhoto) { this.removePhoto = removePhoto; }
    public boolean isRemoveVideo() { return removeVideo; }
    public void setRemoveVideo(boolean removeVideo) { this.removeVideo = removeVideo; }
    public String getVideoUrl() { return videoUrl; }
    public void setVideoUrl(String videoUrl) { this.videoUrl = videoUrl == null || videoUrl.isBlank() ? null : videoUrl.strip(); }

    public boolean isSecret() { return secret; }
    public void setSecret(boolean secret) { this.secret = secret; }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content == null ? null : CoreAddress.in(content.strip(), changedLinks::putIfAbsent); }
    @Override
    public void changeLinks(UnaryOperator<String> change) { setContent(change.apply(content)); }
    @Override
    public Map<String, String> changedLinks() { return changedLinks; }
    public Long getParentId() { return parentId; }
    public void setParentId(Long parentId) { this.parentId = parentId; }
}
