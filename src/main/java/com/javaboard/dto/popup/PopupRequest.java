package com.javaboard.dto.popup;

import com.javaboard.domain.board.ContentFormat;
import com.javaboard.domain.popup.PopupAudience;
import com.javaboard.domain.popup.PopupPlacement;
import com.javaboard.domain.popup.PopupType;
import com.javaboard.dto.common.Codes;
import com.javaboard.dto.common.PlainText;
import com.javaboard.service.storage.PublicImageStore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

@Schema(description = "팝업 등록·수정 요청")
public record PopupRequest(
        @NotBlank(message = "팝업 이름을 입력하세요.") @Size(max = 100, message = "팝업 이름은 100자 이하여야 합니다.")
        @PlainText(message = "팝업 이름에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
        @Schema(description = "관리용 이름, 레이어 팝업에서는 화면 낭독기가 읽는 이름", example = "설 연휴 배송 안내")
        String name,
        @Schema(description = "WINDOW(새 창) 또는 LAYER(레이어), 없으면 LAYER", example = "LAYER")
        PopupType type,
        @Schema(description = "HOME(메인) 또는 ALL(모든 페이지), 없으면 HOME", example = "HOME")
        PopupPlacement placement,
        @Schema(description = "ALL·VISITOR(비회원)·MEMBER(회원), 없으면 ALL", example = "ALL")
        PopupAudience audience,
        @Schema(description = "게시 시작(서비스 시간대, 없으면 바로)", example = "2026-12-24T00:00")
        LocalDateTime startsAt,
        @Schema(description = "게시 종료(서비스 시간대, 이 시각부터 안 보임, 없으면 계속)", example = "2026-12-31T00:00")
        LocalDateTime endsAt,
        @NotNull(message = "너비를 입력하세요.") @Min(value = MIN_SIZE, message = SIZE_MESSAGE)
        @Max(value = MAX_SIZE, message = SIZE_MESSAGE)
        Integer width,
        @NotNull(message = "높이를 입력하세요.") @Min(value = MIN_SIZE, message = SIZE_MESSAGE)
        @Max(value = MAX_SIZE, message = SIZE_MESSAGE)
        Integer height,
        @Min(value = 0, message = POSITION_MESSAGE) @Max(value = MAX_POSITION, message = POSITION_MESSAGE)
        @Schema(description = "위쪽 위치(px), 없으면 가운데")
        Integer positionTop,
        @Min(value = -MAX_POSITION, message = OFFSET_MESSAGE) @Max(value = MAX_POSITION, message = OFFSET_MESSAGE)
        @Schema(description = "가로 위치(px): 화면 가운데에서 팝업 가운데까지, 왼쪽은 음수. 없으면 가운데. 휴대폰에서는 늘 가운데")
        Integer offsetX,
        @Pattern(regexp = PublicImageStore.FILE_NAME, message = "배경 이미지를 다시 올려 주세요.")
        @Schema(description = "POST /api/admin/popups/backgrounds가 돌려준 파일 이름, 없으면 배경 이미지 없음")
        String backgroundImage,
        @Schema(description = "이미지(배경, 또는 이미지 하나뿐인 본문)를 팝업에 채우기: true면 늘리거나 줄여 꽉 채우고 넘치는 가장자리는 잘림, "
                + "false면 원래 크기. 없으면 false")
        Boolean imageFill,
        @Schema(description = "TEXT(텍스트) 또는 RICH(웹편집기), 없으면 TEXT", example = "TEXT")
        ContentFormat contentFormat,
        @Size(max = MAX_CONTENT, message = "내용은 10,000자 이하로 입력하세요.")
        @PlainText(multiline = true, message = "내용에 입력할 수 없는 문자(제어 문자)가 들어 있습니다.")
        @Schema(description = "TEXT: 본문")
        String content,
        @Size(max = 300_000, message = "본문이 너무 깁니다. 내용을 줄여 주세요.")
        @Schema(description = "RICH: 웹편집기 문서(JSON). 서버가 허용된 기능만 남겨 저장합니다.")
        String contentDoc,
        @Size(max = 500, message = "링크 주소는 500자 이하여야 합니다.")
        @Schema(description = "팝업을 누르면 갈 주소(http/https, 없으면 링크 없음)", example = "https://example.com/notice")
        String linkUrl,
        @Schema(description = "링크를 새 창으로 열기")
        Boolean openInNewWindow,
        @NotNull(message = "다시 보지 않기 일수를 입력하세요.") @Min(value = 0, message = HIDE_MESSAGE)
        @Max(value = 365, message = HIDE_MESSAGE)
        @Schema(description = "N일 동안 보지 않기(0이면 안 보임, 1이면 오늘 하루)", example = "1")
        Integer hideDays,
        @NotNull(message = "정렬 순서를 입력하세요.") @Min(value = 0, message = "정렬 순서는 0~9999여야 합니다.")
        @Max(value = 9999, message = "정렬 순서는 0~9999여야 합니다.")
        Integer sortOrder,
        @Schema(description = "false면 보이지 않습니다. 없으면 true.")
        Boolean active
) {
    public static final int MIN_SIZE = 100;
    public static final int MAX_SIZE = 2000;
    public static final int MAX_POSITION = 5000;
    public static final int MAX_CONTENT = 10_000;
    static final String SIZE_MESSAGE = "팝업 크기는 100~2000px이어야 합니다.";
    static final String POSITION_MESSAGE = "위치는 0~5000px이어야 합니다.";
    static final String OFFSET_MESSAGE = "가로 위치는 -5000~5000px이어야 합니다.";
    static final String HIDE_MESSAGE = "다시 보지 않기 일수는 0~365여야 합니다.";

    public PopupRequest {
        name = name == null ? null : name.strip();
        type = type == null ? PopupType.LAYER : type;
        placement = placement == null ? PopupPlacement.HOME : placement;
        audience = audience == null ? PopupAudience.ALL : audience;
        backgroundImage = Codes.optional(backgroundImage);
        imageFill = Boolean.TRUE.equals(imageFill);
        contentFormat = contentFormat == null ? ContentFormat.TEXT : contentFormat;
        content = content == null ? "" : content.strip();
        contentDoc = Codes.optional(contentDoc);
        linkUrl = Codes.optional(linkUrl);
        openInNewWindow = Boolean.TRUE.equals(openInNewWindow);
        active = active == null || active;
    }
}
