package com.javaboard.dto.member;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "관리자 회원 정보 수정 창의 프로필(자기소개·서명·닉네임 아이콘)")
public record AdminMemberProfileView(
        @Schema(description = "자기소개, 없으면 빈 글자", example = "안녕하세요")
        String bio,
        @Schema(description = "서명(글 아래에 보임), 없으면 빈 글자", example = "좋은 하루 되세요")
        String signature,
        @Schema(description = "닉네임 아이콘 주소, 없으면 null", example = "/level-icons/0123456789abcdef0123456789abcdef.png")
        String iconUrl,
        @Schema(description = "닉네임 아이콘 사용 금지", example = "false")
        boolean iconBanned) {
}
