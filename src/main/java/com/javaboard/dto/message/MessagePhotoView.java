package com.javaboard.dto.message;

import io.swagger.v3.oas.annotations.media.Schema;

/** A photo of an opened message, at {@code url} for its sender and receiver ({@code ?size=small}: the small copy). */
@Schema(description = "쪽지에 붙은 사진")
public record MessagePhotoView(
        Long id,
        @Schema(description = "올린 파일 이름") String name,
        @Schema(description = "크기", example = "2.4MB") String size,
        int width, int height,
        @Schema(description = "사진 주소(로그인 필요, 보낸·받은 회원만). 뒤에 ?size=small을 붙이면 작은 사진") String url) {
}
