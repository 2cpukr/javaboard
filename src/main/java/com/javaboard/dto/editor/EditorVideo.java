package com.javaboard.dto.editor;

import io.swagger.v3.oas.annotations.media.Schema;

/** The TikTok video an address leads to, for the web editor. */
@Schema(description = "주소가 가리키는 틱톡 동영상")
public record EditorVideo(@Schema(description = "영상 번호. 편집기 문서의 tiktok 요소에 videoId로 넣음") String id) {
}
