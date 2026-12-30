package com.javaboard.dto.board;

import io.swagger.v3.oas.annotations.media.Schema;

/** What a board's list is narrowed to by its check buttons: a state of its skin's posts and "일반판매" ({@link SellerGroup}). */
@Schema(description = "목록의 체크 버튼")
public record ListChoice(
        @Schema(description = "이 상태의 글만(게시판 정보의 openState의 key). 끄면 null", example = "selling") String state,
        @Schema(description = "일반판매: 판매자 그룹이 아닌 회원의 글만") boolean general) {

    public static final ListChoice NONE = new ListChoice(null, false);

    public ListChoice {
        state = state == null || state.isBlank() ? null : state;
    }

    /** Both what this one and the other narrow to. */
    public ListChoice or(ListChoice other) {
        return new ListChoice(state != null ? state : other.state, general || other.general);
    }

    /** This one with the state's check pressed. */
    public ListChoice pressed(PostState pressed) {
        return new ListChoice(pressed.key().equals(state) ? null : pressed.key(), general);
    }

    /** This one with "일반판매" pressed. */
    public ListChoice pressedGeneral() {
        return new ListChoice(state, !general);
    }
}
