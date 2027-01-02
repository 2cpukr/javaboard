package com.javaboard.dto.app;

import io.swagger.v3.oas.annotations.media.Schema;

/** The member's own profile text in the app, as the member page's form shows it. */
@Schema(description = "내 프로필 글")
public record AppBioView(
        @Schema(description = "프로필 글(일반 텍스트, 주소는 보일 때 링크), 안 썼으면 빈 문자열") String content,
        @Schema(description = "다른 회원에게 공개") boolean open,
        @Schema(description = "웹편집기로 쓴 글. content는 꾸밈을 뺀 글자이고, 글을 바꿔 저장하면 꾸밈이 없어짐") boolean rich,
        @Schema(description = "최대 글자 수(사이트 설정 member.bio_max_length)", example = "200") int maxLength) {
}
