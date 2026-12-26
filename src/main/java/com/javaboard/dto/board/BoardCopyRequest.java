package com.javaboard.dto.board;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "저장하면서 다른 게시판에서 함께 가져올 것(다른 게시판 설정 복사). 게시판과 한 번에 저장되거나 모두 저장되지 않습니다.")
public record BoardCopyRequest(
        @NotNull(message = "가져올 게시판을 고르세요.")
        @Schema(description = "가져올 게시판 id", example = "1")
        Long from,
        @Schema(description = "권한 표에 보이는 허용. 그 게시판이 그룹의 권한을 따르면 이 게시판도 따름. 없으면 false.", example = "true")
        Boolean acl,
        @Schema(description = "포인트. 없으면 false.", example = "true")
        Boolean points,
        @Schema(description = "글쓰기 양식과 안내문. 없으면 false.", example = "false")
        Boolean writeTexts,
        @Schema(description = "스킨 설정(두 게시판의 스킨이 같을 때만). 없으면 false.", example = "false")
        Boolean skinOptions) {

    public BoardCopyRequest {
        acl = Boolean.TRUE.equals(acl);
        points = Boolean.TRUE.equals(points);
        writeTexts = Boolean.TRUE.equals(writeTexts);
        skinOptions = Boolean.TRUE.equals(skinOptions);
    }
}
