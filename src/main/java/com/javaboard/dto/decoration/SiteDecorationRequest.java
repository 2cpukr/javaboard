package com.javaboard.dto.decoration;

import com.javaboard.dto.common.PlainText;
import com.javaboard.service.storage.PublicImageStore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

@Schema(description = "명절 장식 등록·수정 요청. 그림은 POST /api/admin/site-decorations/images/{place}가 돌려준 파일 이름이고, topImage, leftImage, rightImage 가운데 하나는 있어야 합니다.")
public record SiteDecorationRequest(
        @NotBlank(message = "이름을 입력하세요.") @Size(max = 100, message = "이름은 100자 이하여야 합니다.")
        @PlainText(message = "이름에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
        @Schema(description = "관리용 이름(화면에는 보이지 않음)", example = "설날")
        String name,
        @Pattern(regexp = PublicImageStore.FILE_NAME, message = PICTURE_AGAIN)
        @Schema(description = "맨 위 그림", example = "0123456789abcdef0123456789abcdef.png")
        String topImage,
        @Pattern(regexp = PublicImageStore.FILE_NAME, message = PICTURE_AGAIN)
        @Schema(description = "휴대폰 맨 위에 따로 보일 그림(없으면 topImage의 가운데)", example = "0123456789abcdef0123456789abcdef.png")
        String topPhoneImage,
        @Pattern(regexp = PublicImageStore.FILE_NAME, message = PICTURE_AGAIN)
        @Schema(description = "본문 왼쪽 그림", example = "0123456789abcdef0123456789abcdef.png")
        String leftImage,
        @Pattern(regexp = PublicImageStore.FILE_NAME, message = PICTURE_AGAIN)
        @Schema(description = "본문 오른쪽 그림", example = "0123456789abcdef0123456789abcdef.png")
        String rightImage,
        @Min(value = 0, message = DOWN_MESSAGE) @Max(value = MAX_PLACE, message = DOWN_MESSAGE)
        @Schema(description = "왼쪽 그림의 위쪽 위치(px): 머리글에서 아래로. 없으면 머리글 바로 아래")
        Integer leftDown,
        @Min(value = -MAX_PLACE, message = ACROSS_MESSAGE) @Max(value = MAX_PLACE, message = ACROSS_MESSAGE)
        @Schema(description = "왼쪽 그림의 가로 위치(px): 본문 가장자리에서 바깥으로, 음수면 본문에 걸침. 없으면 저절로")
        Integer leftAcross,
        @Min(value = 0, message = DOWN_MESSAGE) @Max(value = MAX_PLACE, message = DOWN_MESSAGE)
        @Schema(description = "오른쪽 그림의 위쪽 위치(px): 머리글에서 아래로. 없으면 머리글 바로 아래")
        Integer rightDown,
        @Min(value = -MAX_PLACE, message = ACROSS_MESSAGE) @Max(value = MAX_PLACE, message = ACROSS_MESSAGE)
        @Schema(description = "오른쪽 그림의 가로 위치(px): 본문 가장자리에서 바깥으로, 음수면 본문에 걸침. 없으면 저절로")
        Integer rightAcross,
        @Schema(description = "보이기 시작(서비스 시간대, 없으면 바로)", example = "2027-02-05T00:00")
        LocalDateTime startsAt,
        @Schema(description = "끝(서비스 시간대, 이 시각부터 안 보임, 없으면 계속)", example = "2027-02-10T00:00")
        LocalDateTime endsAt,
        @Schema(description = "false면 보이지 않습니다. 없으면 true.")
        Boolean active
) {
    public static final String PICTURE_AGAIN = "그림을 다시 올려 주세요.";
    public static final int MAX_PLACE = 2000;
    private static final String DOWN_MESSAGE = "위에서는 0~" + MAX_PLACE + " 사이여야 합니다.";
    private static final String ACROSS_MESSAGE = "본문에서는 -" + MAX_PLACE + "~" + MAX_PLACE + " 사이여야 합니다.";

    public SiteDecorationRequest {
        name = name == null ? null : name.strip();
        topImage = orNone(topImage);
        topPhoneImage = orNone(topPhoneImage);
        leftImage = orNone(leftImage);
        rightImage = orNone(rightImage);
        if (leftImage == null) { // A place without its picture means nothing.
            leftDown = leftAcross = null;
        }
        if (rightImage == null) {
            rightDown = rightAcross = null;
        }
        active = active == null || active;
    }

    private static String orNone(String image) {
        return image == null || image.isBlank() ? null : image;
    }
}
