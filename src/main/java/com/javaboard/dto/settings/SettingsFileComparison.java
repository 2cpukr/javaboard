package com.javaboard.dto.settings;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "설정 파일과 지금 사이트의 다른 점")
public record SettingsFileComparison(
        @Schema(description = "파일을 내려받은 시각(사이트 시간대). 파일에 없으면 null", example = "2026-12-29 17:00") String savedAt,
        @Schema(description = "바뀔 설정") List<Change> changes,
        @Schema(description = "바뀔 배치와 더할 차단") List<Part> parts,
        @Schema(description = "지금과 다르지만 적용하지 않는 것") List<Refused> refused,
        @Schema(description = "적용할 때 그대로 보내는 확인 값") String seen
) {
    public record Change(String key, String name, @Schema(description = "지금 값") String now,
                         @Schema(description = "파일 값") String value,
                         @Schema(description = "이 값으로 바꾸면 생길 일") List<String> warnings) {
    }

    public record Part(String key, @Schema(example = "이메일 도메인 차단 35개 더하기") String title,
                       @Schema(description = "덧붙이는 설명, 없으면 null") String note,
                       @Schema(description = "접어 두고 보일 때의 이름, 펼쳐 보이면 null") String folded, List<Line> lines,
                       @Schema(description = "게시판마다 고르는 것이면 그 목록, 아니면 null") Boards boards) {
    }

    public record Boards(@Schema(description = "파일에 있는 게시판 이름(순서가 번호)") List<String> inFile,
                         @Schema(description = "이 사이트의 게시판") List<Board> here) {
    }

    public record Board(Long id, String name, String code, @Schema(description = "고른 파일의 게시판 번호, 안 골랐으면 null") Integer from,
                        @Schema(description = "이 게시판에서 바뀔 것") List<Line> lines) {
    }

    public record Line(String name, @Schema(description = "지금, 없으면 null") String now,
                       @Schema(description = "바뀐 뒤, 없으면 null") String value) {
    }

    public record Refused(@Schema(description = "무엇의 하나인지, 설정이면 null", example = "IP 차단") String kind, String key,
                          @Schema(description = "적용하지 않는 이유") String reason) {
    }
}
