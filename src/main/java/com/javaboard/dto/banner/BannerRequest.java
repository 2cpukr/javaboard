package com.javaboard.dto.banner;

import com.javaboard.service.storage.PublicImageStore;

import com.javaboard.domain.banner.Banner;
import com.javaboard.domain.banner.BannerDevice;
import com.javaboard.domain.banner.BannerType;
import com.javaboard.dto.common.Codes;
import com.javaboard.dto.common.PlainText;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "배너 등록·수정 요청. 유형에 맞는 항목만 저장하고 다른 유형의 항목은 비웁니다.")
public record BannerRequest(
        @NotEmpty(message = "배너 그룹을 하나 이상 고르세요.") @Size(max = 100, message = "배너 그룹은 100개까지 고를 수 있습니다.")
        @Schema(description = "배너가 들어갈 그룹. 이미지·기간·비율은 모든 그룹에서 같음", example = "[1, 4]")
        List<@NotNull(message = "배너 그룹을 고르세요.") Long> groupIds,
        @NotBlank(message = "배너 이름을 입력하세요.") @Size(max = 100, message = "배너 이름은 100자 이하여야 합니다.")
        @PlainText(message = "배너 이름에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
        @Schema(description = "관리용 이름(화면에는 보이지 않음)", example = "겨울 이벤트")
        String name,
        @NotNull(message = "배너 유형을 고르세요.")
        BannerType type,
        @Pattern(regexp = IMAGE_FILE, message = "이미지를 다시 올려 주세요.")
        @Schema(description = "IMAGE: POST /api/admin/banners/images가 돌려준 파일 이름", example = "0123456789abcdef0123456789abcdef.png")
        String imageFile,
        @Size(max = 200, message = "이미지 설명은 200자 이하여야 합니다.")
        @PlainText(message = "이미지 설명에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
        @Schema(description = "IMAGE: 이미지 설명(화면 낭독기·이미지가 안 보일 때)", example = "겨울 이벤트 안내")
        String imageAlt,
        @Size(max = 500, message = "링크 주소는 500자 이하여야 합니다.")
        @Schema(description = "IMAGE: 누르면 갈 주소(http/https, 없으면 링크 없음)", example = "https://example.com/event")
        String linkUrl,
        @Schema(description = "IMAGE: 새 창으로 열기")
        Boolean openInNewWindow,
        @Pattern(regexp = "^ca-pub-\\d{10,20}$", message = "게시자 ID는 ca-pub-숫자 형식이어야 합니다.")
        @Schema(description = "ADSENSE: 게시자 ID", example = "ca-pub-1234567890123456")
        String adsenseClient,
        @Pattern(regexp = "^\\d{5,20}$", message = "광고 단위 ID는 숫자 5~20자리여야 합니다.")
        @Schema(description = "ADSENSE: 광고 단위(슬롯) ID", example = "1234567890")
        String adsenseSlot,
        @Schema(description = "보일 기기, 없으면 ALL", example = "ALL")
        BannerDevice device,
        @Schema(description = "게시 시작(서비스 시간대, 없으면 바로)", example = "2026-12-01T00:00")
        LocalDateTime startsAt,
        @Schema(description = "게시 종료(서비스 시간대, 이 시각부터 안 보임, 없으면 계속)", example = "2026-12-31T00:00")
        LocalDateTime endsAt,
        @NotNull(message = "정렬 순서를 입력하세요.") @Min(value = 0, message = "정렬 순서는 0~9999여야 합니다.")
        @Max(value = 9999, message = "정렬 순서는 0~9999여야 합니다.")
        Integer sortOrder,
        @Min(value = 1, message = "노출 비율은 1~100이어야 합니다.") @Max(value = 100, message = "노출 비율은 1~100이어야 합니다.")
        @Schema(description = "번갈아 나오는 위치에서 다른 배너와 견준 노출 비율(1~100, 없으면 50)", example = "80")
        Integer share,
        @Schema(description = "false면 보이지 않습니다. 없으면 true.")
        Boolean active
) {
    /** Stored image names: 32 hex characters and the type's extension, given by the server. */
    public static final String IMAGE_FILE = PublicImageStore.FILE_NAME;

    public BannerRequest {
        name = name == null ? null : name.strip();
        imageFile = Codes.optional(imageFile);
        imageAlt = Codes.optional(imageAlt);
        linkUrl = Codes.optional(linkUrl);
        openInNewWindow = Boolean.TRUE.equals(openInNewWindow);
        adsenseClient = Codes.optional(adsenseClient);
        adsenseSlot = Codes.optional(adsenseSlot);
        device = device == null ? BannerDevice.ALL : device;
        share = share == null ? Banner.EVEN_SHARE : share;
        active = active == null || active;
    }
}
