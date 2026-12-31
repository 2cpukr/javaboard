package com.javaboard.dto.board;

import com.javaboard.dto.common.PlainText;
import com.javaboard.dto.common.Codes;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.BoardEditor;
import com.javaboard.domain.board.BoardPopular;
import com.javaboard.domain.board.CategoryMode;
import com.javaboard.domain.board.ContentFormat;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.ImagePosition;
import com.javaboard.domain.board.NewMark;
import com.javaboard.domain.board.ListScope;
import com.javaboard.domain.board.SecretMode;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

@Schema(description = "게시판 등록·수정 요청. 코드는 등록할 때만 쓰고 이후 바꿀 수 없습니다(수정 때는 무시).")
public record BoardRequest(
        @NotNull(message = "게시판 그룹을 선택하세요.")
        @Schema(description = "소속 게시판 그룹 id", example = "1")
        Long groupId,
        @Pattern(regexp = Codes.PATTERN, message = Codes.MESSAGE)
        @Schema(description = "게시판 코드(등록 때 필수, 주소 /boards/<코드>). 앞뒤 공백을 지우고 소문자로 바꿉니다.", example = "free")
        String code,
        @PlainText(message = "게시판 이름에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
        @NotBlank(message = "게시판 이름을 입력하세요.") @Size(max = 100, message = "게시판 이름은 100자 이하여야 합니다.")
        @Schema(example = "자유게시판")
        String name,
        @PlainText(message = "설명에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
        @Size(max = 255, message = "설명은 255자 이하여야 합니다.")
        @Schema(example = "자유롭게 이야기를 나눕니다.")
        String description,
        @NotNull(message = "한 쪽에 보이는 글 수를 입력하세요.") @Min(value = 5, message = "한 쪽에 보이는 글 수는 5~100이어야 합니다.")
        @Max(value = 100, message = "한 쪽에 보이는 글 수는 5~100이어야 합니다.")
        @Schema(description = "한 페이지에 보이는 글 수", example = "20")
        Integer pageRows,
        @NotNull(message = "지운 댓글을 어떻게 보일지 선택하세요.")
        @Schema(description = "답글이 달린 댓글을 지웠을 때: SHOW_TEXT(\"삭제된 댓글입니다.\" 표시) 또는 HIDE(흔적 없이 숨기고 답글은 표시)",
                example = "SHOW_TEXT")
        DeletedCommentDisplay deletedCommentDisplay,
        @Schema(description = "false면 화면에 보이지 않습니다. 없으면 true.", example = "true")
        Boolean active,
        @Schema(description = "글 추천 사용. 없으면 false.", example = "true")
        Boolean useRecommend,
        @Schema(description = "글 비추천 사용. 없으면 false.", example = "false")
        Boolean useDisrecommend,
        @Schema(description = "목록에 추천·비추천 수 표시(쓰는 것만). 없으면 false.", example = "true")
        Boolean showVotesInList,
        @Schema(description = "글·댓글 신고 사용. 없으면 false.", example = "true")
        Boolean useReport,
        @Schema(description = "글에 투표 만들기 허용. 없으면 false.", example = "false")
        Boolean usePoll,
        @Schema(description = "회원의 글 스크랩 허용. 없으면 false.", example = "false")
        Boolean useScrap,
        @Schema(description = "비밀글: OFF(안 씀), OPTIONAL(작성자 선택), ALWAYS(항상 비밀글). 없으면 OFF.", example = "OFF")
        SecretMode secretMode,
        @Schema(description = "목록 범위: ALL(전체), OWN(본인 글만 — 1:1 문의, 관리자·게시판 관리자는 전체). 없으면 ALL.", example = "ALL")
        ListScope listScope,
        @Schema(description = "글에 파일 첨부 허용. 없으면 false.", example = "true")
        Boolean useAttachment,
        @Min(value = 1, message = "첨부 파일 수는 1~20개여야 합니다.") @Max(value = BoardAttachments.MAX_COUNT, message = "첨부 파일 수는 1~20개여야 합니다.")
        @Schema(description = "글 하나에 첨부할 수 있는 파일 수(1~20). 없으면 5.", example = "5")
        Integer attachmentMaxCount,
        @Min(value = 1, message = "파일 크기는 1~100MB여야 합니다.") @Max(value = MAX_FILE_MB, message = "파일 크기는 1~100MB여야 합니다.")
        @Schema(description = "파일 하나의 최대 크기(MB, 1~100; 사이트 설정 attachment.max_file_mb를 넘지 못함). 없으면 5.", example = "5")
        Integer attachmentMaxMb,
        @Size(max = 500, message = "허용 확장자는 500자 이하여야 합니다.")
        @Schema(description = "허용 확장자(쉼표로 구분, 비우면 모든 파일). 소문자·쉼표 형식으로 저장합니다.", example = "pdf, zip, hwp")
        String attachmentExtensions,
        @Schema(description = "이미지(PNG·JPEG·GIF·WebP, 내용으로 확인)만 첨부. 없으면 false.", example = "false")
        Boolean attachmentImagesOnly,
        @Schema(description = "첨부 이미지를 보여 주는 곳: TOP(본문 위) 또는 BOTTOM(본문 아래). 없으면 TOP.", example = "TOP")
        ImagePosition attachmentImagePosition,
        @Min(value = BoardAttachments.MIN_IMAGE_WIDTH, message = "이미지 너비는 100~2000px이어야 합니다.")
        @Max(value = BoardAttachments.MAX_IMAGE_WIDTH, message = "이미지 너비는 100~2000px이어야 합니다.")
        @Schema(description = "글에 보이는 이미지의 최대 너비(px). 더 넓은 이미지는 이 너비로 줄인 사본을 보여 줍니다. 없으면 800.", example = "800")
        Integer attachmentImageWidth,
        @Schema(description = "첨부 이미지의 원본 보기 허용(다운로드 권한 필요). 없으면 false.", example = "false")
        Boolean attachmentOriginalView,
        @Schema(description = "글 내용 입력 방식: TEXT(텍스트만) 또는 RICH(웹편집기). 없으면 TEXT.", example = "TEXT")
        ContentFormat contentEditor,
        @Min(value = 1, message = "편집기 이미지 크기는 1~100MB여야 합니다.") @Max(value = MAX_FILE_MB, message = "편집기 이미지 크기는 1~100MB여야 합니다.")
        @Schema(description = "웹편집기 이미지 하나의 최대 크기(MB, 1~100; 사이트 설정 attachment.max_file_mb를 넘지 못함). 없으면 5.", example = "5")
        Integer editorImageMaxMb,
        @Min(value = 0, message = "새 글 표시는 0~8760시간이어야 합니다.") @Max(value = NewMark.MAX_HOURS, message = "새 글 표시는 0~8760시간이어야 합니다.")
        @Schema(description = "글·댓글에 새 글 표시(N)를 붙이는 시간(쓴 뒤 몇 시간, 0이면 표시 안 함). 없으면 24.", example = "24")
        Integer newMarkHours,
        @Pattern(regexp = "^[a-z][a-z0-9_]{1,29}$", message = "스킨을 다시 고르세요.")
        @Schema(description = "목록 스킨: basic(기본) 또는 gallery(갤러리). 없으면 basic.", example = "basic")
        String skin,
        @Pattern(regexp = "^[a-z][a-z0-9_]{1,29}$", message = "최신글 스킨을 다시 고르세요.")
        @Schema(description = "홈 화면 최신글 스킨: basic(기본) 또는 gallery(갤러리). 없으면 basic.", example = "basic")
        String latestSkin,
        @Schema(description = "인기글 선정 사용(비밀글·공지글·1:1 문의 게시판 글은 제외). 없으면 false.", example = "false")
        Boolean popularEnabled,
        @Min(value = 0, message = "인기글 추천 수는 0 이상이어야 합니다.") @Max(value = MAX_POPULAR, message = "인기글 추천 수가 너무 큽니다.")
        @Schema(description = "추천 수가 이 값 이상이 되면 바로 인기글로 등록(0이면 안 씀). 없으면 0.", example = "10")
        Integer popularMinRecommends,
        @Min(value = 0, message = "인기글 조회 수는 0 이상이어야 합니다.") @Max(value = MAX_POPULAR, message = "인기글 조회 수가 너무 큽니다.")
        @Schema(description = "조회 수가 이 값 이상이 되면 바로 인기글로 등록(0이면 안 씀). 없으면 0.", example = "500")
        Integer popularMinViews,
        @Schema(description = "관리자가 정한 전체 공지를 이 게시판 목록 맨 위에 보임. 없으면 true.", example = "true")
        Boolean showGlobalNotices,
        @Schema(description = "글쓴이가 글에 추첨을 붙일 수 있음. 없으면 false.", example = "false")
        Boolean useGiveaway,
        @Schema(description = "글 보기 아래에 게시판 목록을 보임. 없으면 false.", example = "false")
        Boolean listUnderPost,
        /** The list offers "사진 글만". */
        Boolean photoFilter,
        @Schema(description = "새 글과 고친 글을 AI가 보고 광고로 의심되면 신고 관리에 올림(글이 바깥 AI로 감, 댓글과 사진은 ad_check 설정). 없으면 false.", example = "false")
        Boolean findAds,
        @Schema(description = "회원이 댓글에 사진 1장을 넣을 수 있음. 없으면 false.", example = "false")
        Boolean commentPhotos,
        @Schema(description = "회원이 댓글에 동영상 링크(유튜브·틱톡·인스타그램 릴스) 1개를 넣을 수 있음. 없으면 false.", example = "false")
        Boolean commentVideos,
        @Schema(description = "새 비밀 댓글을 글쓴이와 답글 받는 사람도 봄(false면 댓글 쓴 사람과 관리자만). 없으면 false.", example = "false")
        Boolean secretCommentsShared,
        @Schema(description = "글쓴이가 비밀글로 바꾼 글을 그 글에 댓글을 단 회원도 계속 봄(false면 글쓴이와 관리자만). 없으면 false.", example = "false")
        Boolean secretPostsShared,
        @Schema(description = "다른 회원의 댓글(답글 포함)이 이만큼 달리면 글쓴이가 수정할 수 없음(0은 막지 않음). 없으면 0.", example = "0")
        @Min(value = 0, message = "수정을 막는 댓글 수는 0~1000개로 입력하세요.")
        @Max(value = 1000, message = "수정을 막는 댓글 수는 0~1000개로 입력하세요.")
        Integer editLockComments,
        @Schema(description = "다른 회원의 댓글이 이만큼 달리면 글쓴이가 삭제할 수 없음(0은 막지 않음). 없으면 1.", example = "1")
        @Min(value = 0, message = "삭제를 막는 댓글 수는 0~1000개로 입력하세요.")
        @Max(value = 1000, message = "삭제를 막는 댓글 수는 0~1000개로 입력하세요.")
        Integer deleteLockComments,
        @Schema(description = "글쓴이가 자기 글의 댓글을 닫을 수 있음(관리자는 늘 가능). 없으면 false.", example = "false")
        Boolean authorClosesComments,
        @Schema(description = "글쓴이는 다른 회원의 댓글이 이만큼 달린 뒤에 닫을 수 있음(0은 제한 없음). 없으면 10.", example = "10")
        @Min(value = 0, message = "글쓴이가 닫을 수 있는 댓글 수는 0~1000개로 입력하세요.")
        @Max(value = 1000, message = "글쓴이가 닫을 수 있는 댓글 수는 0~1000개로 입력하세요.")
        Integer closeCommentsFrom,
        @Schema(description = "회원이 이 게시판에 쓴 자기 글을 \"내 글 모음\"에 넣을 수 있음. 없으면 false.", example = "false")
        Boolean useCollection,
        @Schema(description = "카테고리: OFF(안 씀), OPTIONAL(선택), REQUIRED(필수). 없으면 OFF.", example = "OFF")
        CategoryMode categoryMode,
        @Valid @Size(max = MAX_CATEGORIES, message = "카테고리는 50개까지 만들 수 있습니다.")
        @Schema(description = "카테고리(보이는 순서대로). id가 있으면 그 카테고리를 고치고 없으면 새로 만들며, 빠진 것은 지웁니다"
                + "(그 글은 카테고리 없이 남음). 없으면 그대로 둡니다.")
        List<@NotNull(message = "카테고리 이름을 입력하세요.") CategoryRequest> categories,
        @Valid
        @Schema(description = "다른 게시판에서 함께 가져올 것. 없으면 가져오지 않습니다.")
        BoardCopyRequest copy
) {
    public static final int MAX_POPULAR = 1_000_000_000;

    public static final int MAX_FILE_MB = 100;

    public static final int MAX_CATEGORIES = 50;

    public BoardRequest {
        code = Codes.normalize(code);
        name = name == null ? null : name.strip();
        description = Codes.optional(description);
        active = active == null || active;
        useRecommend = Boolean.TRUE.equals(useRecommend);
        useDisrecommend = Boolean.TRUE.equals(useDisrecommend);
        showVotesInList = Boolean.TRUE.equals(showVotesInList);
        useReport = Boolean.TRUE.equals(useReport);
        usePoll = Boolean.TRUE.equals(usePoll);
        useScrap = Boolean.TRUE.equals(useScrap);
        secretMode = secretMode == null ? SecretMode.OFF : secretMode;
        listScope = listScope == null ? ListScope.ALL : listScope;
        var off = BoardAttachments.OFF;
        useAttachment = Boolean.TRUE.equals(useAttachment);
        attachmentMaxCount = attachmentMaxCount == null ? off.maxCount() : attachmentMaxCount;
        attachmentMaxMb = attachmentMaxMb == null ? off.maxKb() / 1024 : attachmentMaxMb;
        attachmentExtensions = BoardAttachments.normalize(attachmentExtensions);
        attachmentImagesOnly = Boolean.TRUE.equals(attachmentImagesOnly);
        attachmentImagePosition = attachmentImagePosition == null ? off.imagePosition() : attachmentImagePosition;
        attachmentImageWidth = attachmentImageWidth == null ? off.imageWidth() : attachmentImageWidth;
        attachmentOriginalView = Boolean.TRUE.equals(attachmentOriginalView);
        contentEditor = contentEditor == null ? ContentFormat.TEXT : contentEditor;
        editorImageMaxMb = editorImageMaxMb == null ? BoardEditor.TEXT.imageMaxKb() / 1024 : editorImageMaxMb;
        newMarkHours = newMarkHours == null ? NewMark.DEFAULT_HOURS : newMarkHours;
        skin = skin == null || skin.isBlank() ? BoardSettings.DEFAULT_SKIN : skin.strip();
        latestSkin = latestSkin == null || latestSkin.isBlank() ? BoardSettings.DEFAULT_SKIN : latestSkin.strip();
        popularEnabled = Boolean.TRUE.equals(popularEnabled);
        popularMinRecommends = popularMinRecommends == null ? 0 : popularMinRecommends;
        popularMinViews = popularMinViews == null ? 0 : popularMinViews;
        showGlobalNotices = showGlobalNotices == null || showGlobalNotices;
        useGiveaway = Boolean.TRUE.equals(useGiveaway);
        listUnderPost = Boolean.TRUE.equals(listUnderPost);
        photoFilter = Boolean.TRUE.equals(photoFilter);
        findAds = Boolean.TRUE.equals(findAds);
        commentPhotos = Boolean.TRUE.equals(commentPhotos);
        commentVideos = Boolean.TRUE.equals(commentVideos);
        secretCommentsShared = Boolean.TRUE.equals(secretCommentsShared);
        secretPostsShared = Boolean.TRUE.equals(secretPostsShared);
        editLockComments = editLockComments == null ? 0 : editLockComments;
        deleteLockComments = deleteLockComments == null ? Board.DEFAULT_DELETE_LOCK_COMMENTS : deleteLockComments;
        authorClosesComments = Boolean.TRUE.equals(authorClosesComments);
        closeCommentsFrom = closeCommentsFrom == null ? Board.DEFAULT_CLOSE_COMMENTS_FROM : closeCommentsFrom;
        useCollection = Boolean.TRUE.equals(useCollection);
        categoryMode = categoryMode == null ? CategoryMode.OFF : categoryMode;
    }

    /** Taking part in popular posts needs at least one criterion. */
    @AssertTrue(message = "인기글 추천 수나 조회 수를 하나 이상 입력하세요.")
    @Schema(hidden = true)
    public boolean isPopularMinimums() {
        return !popularEnabled || popularMinRecommends > 0 || popularMinViews > 0;
    }

    public BoardSettings settings() {
        return new BoardSettings(name, description, pageRows, deletedCommentDisplay, 0, active,
                new BoardVoting(useRecommend, useDisrecommend, showVotesInList), useReport, usePoll,
                new BoardAttachments(useAttachment, attachmentMaxCount, attachmentMaxMb * 1024, attachmentExtensions,
                        attachmentImagesOnly, attachmentImagePosition, attachmentImageWidth, attachmentOriginalView),
                new BoardEditor(contentEditor, editorImageMaxMb * 1024), new NewMark(newMarkHours), skin, latestSkin, useScrap, secretMode, listScope,
                new BoardPopular(popularEnabled, Math.max(popularMinRecommends, 0), Math.max(popularMinViews, 0)));
    }
}
