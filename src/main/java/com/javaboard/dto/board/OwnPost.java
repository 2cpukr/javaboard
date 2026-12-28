package com.javaboard.dto.board;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

/** What its author may do with a post as it is now, beyond the board's permissions ({@code service/board/OwnPosts}). */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "내 글에 할 수 있는 것")
public record OwnPost(
        @Schema(description = "지금 수정할 수 없는 까닭(수정할 수 있으면 null)") String editRefusal,
        @Schema(description = "수정 화면 대신 비밀글로 바꾸거나 해제하기 전에 물을 말(PUT .../secret, 수정할 수 있거나 고를 수 없는 게시판이면 null)")
        String secretAsk,
        @Schema(description = "수정 화면에서 비밀글로 고르면 볼 사람(댓글 단 회원도 보는 게시판만)") String secretReaders,
        @Schema(description = "댓글을 아직 닫을 수 없는 까닭(다른 회원의 댓글이 모자람). 닫을 수 있거나 닫는 게시판이 아니면 null")
        String closeRefusal) {
}
