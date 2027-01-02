package com.javaboard.dto.logo;

import com.javaboard.service.storage.PublicImageStore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;

@Schema(description = "기본 로고 그림 저장 요청. 둘 다 없으면 사이트의 원래 로고로 돌아갑니다.")
public record OwnLogoRequest(
        @Pattern(regexp = PublicImageStore.FILE_NAME, message = "그림을 다시 올려 주세요.")
        @Schema(description = "POST /api/admin/site-logos/images가 돌려준 파일 이름", example = "0123456789abcdef0123456789abcdef.png")
        String imageFile,
        @Pattern(regexp = PublicImageStore.FILE_NAME, message = "그림을 다시 올려 주세요.")
        @Schema(description = "휴대폰 화면에 따로 보일 그림의 파일 이름(없으면 imageFile이 휴대폰에서도 보임)", example = "fedcba9876543210fedcba9876543210.png")
        String phoneImageFile
) {
    public OwnLogoRequest {
        imageFile = imageFile == null || imageFile.isBlank() ? null : imageFile;
        phoneImageFile = phoneImageFile == null || phoneImageFile.isBlank() ? null : phoneImageFile;
    }
}
