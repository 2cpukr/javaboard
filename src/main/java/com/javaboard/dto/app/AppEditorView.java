package com.javaboard.dto.app;

import com.javaboard.dto.editor.EditorFormView;
import com.javaboard.service.app.AppApi;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** What the app needs to write or edit a post with the web editor's tools ({@link EditorFormView}). */
@Schema(description = "앱 편집기에 필요한 값")
public record AppEditorView(
        @Schema(description = "이 게시판이 웹편집기를 쓰는지. false면 일반 텍스트로만 씀(나머지 값 없음)") boolean enabled,
        @Schema(description = "시작할 문서(편집기 JSON). 고칠 글이면 그 글, 새 글이면 글쓰기 양식") String doc,
        @Schema(description = "쓸 수 있는 도구(bold, image, youtube, tiktok 등, 관리자 설정)") List<String> features,
        @Schema(description = "고를 수 있는 글자색(키:이름)") List<String> colors,
        @Schema(description = "이미지 올리는 주소(multipart file). 올린 이미지는 이 주소/{id}에서 토큰으로 받음") String uploadUrl,
        @Schema(description = "이미지 하나의 최대 크기(바이트)") long imageMaxBytes) {

    public static AppEditorView of(EditorFormView form) {
        return new AppEditorView(form.enabled(), form.doc(), form.features(), form.colors(),
                form.uploadUrl() == null ? null : AppApi.PREFIX + form.uploadUrl(), form.imageMaxBytes());
    }
}
