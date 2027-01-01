package com.javaboard.dto.editor;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "웹편집기 허용·금지 정책")
public record EditorPolicyView(
        @Schema(description = "관리자가 켜고 끄는 기능(화면 순서)") List<Feature> features,
        @Schema(description = "휴대폰(모바일 웹과 앱)에 먼저 보일 기능 이름(보이는 순서, 허용한 것만)", example = "[\"image\", \"bold\"]") List<String> phoneTools,
        @Schema(description = "사진 한 장의 최대 크기(MB)", example = "20") int imageMaxMb,
        @Schema(description = "언제나 허용되는 문서 구조") List<Rule> alwaysAllowed,
        @Schema(description = "설정과 관계없이 언제나 금지되는 것") List<Rule> alwaysForbidden
) {

    /** The allowed features a phone shows first, in their order. */
    public List<Feature> onPhones() {
        return phoneTools.stream().flatMap(key -> features.stream().filter(feature -> feature.key().equals(key))).toList();
    }

    /** The other allowed features, which a phone keeps behind "더보기". */
    public List<Feature> behindMore() {
        return features.stream().filter(feature -> feature.allowed() && !phoneTools.contains(feature.key())).toList();
    }

    @Schema(description = "웹편집기 기능 하나")
    public record Feature(
            @Schema(description = "기능 이름(설정 값)", example = "image") String key,
            @Schema(description = "화면 이름", example = "이미지") String label,
            @Schema(description = "설명") String description,
            @Schema(description = "서버가 만드는 HTML") String output,
            @Schema(description = "지금 허용 여부") boolean allowed) {
    }

    @Schema(description = "고정 규칙 하나")
    public record Rule(String label, String description) {
    }
}
