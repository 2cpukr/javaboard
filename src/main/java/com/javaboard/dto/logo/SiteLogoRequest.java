package com.javaboard.dto.logo;

import com.javaboard.dto.common.PlainText;
import com.javaboard.service.storage.PublicImageStore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

@Schema(description = "로고 등록·수정 요청")
public record SiteLogoRequest(
        @NotBlank(message = "이름을 입력하세요.") @Size(max = 100, message = "이름은 100자 이하여야 합니다.")
        @PlainText(message = "이름에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
        @Schema(description = "관리용 이름(화면에는 보이지 않음)", example = "설날")
        String name,
        @NotNull(message = "그림을 올려 주세요.") @Pattern(regexp = PublicImageStore.FILE_NAME, message = "그림을 다시 올려 주세요.")
        @Schema(description = "POST /api/admin/site-logos/images가 돌려준 파일 이름", example = "0123456789abcdef0123456789abcdef.png")
        String imageFile,
        @Pattern(regexp = PublicImageStore.FILE_NAME, message = "그림을 다시 올려 주세요.")
        @Schema(description = "휴대폰 화면에 따로 보일 그림의 파일 이름(없으면 imageFile이 휴대폰에서도 보임)", example = "fedcba9876543210fedcba9876543210.png")
        String phoneImageFile,
        @Schema(description = "보이기 시작(서비스 시간대, 없으면 바로)", example = "2027-02-05T00:00")
        LocalDateTime startsAt,
        @Schema(description = "끝(서비스 시간대, 이 시각부터 안 보임, 없으면 계속)", example = "2027-02-10T00:00")
        LocalDateTime endsAt,
        @Schema(description = "false면 보이지 않습니다. 없으면 true.")
        Boolean active
) {
    public SiteLogoRequest {
        name = name == null ? null : name.strip();
        phoneImageFile = phoneImageFile == null || phoneImageFile.isBlank() ? null : phoneImageFile;
        active = active == null || active;
    }
}
