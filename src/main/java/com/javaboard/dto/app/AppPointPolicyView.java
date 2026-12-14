package com.javaboard.dto.app;

import com.javaboard.service.point.policy.PointPolicySection;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** The point policy for the app: the same parts as the web page (/policies/points), made from the current settings. */
@Schema(description = "포인트 정책(웹 /policies/points와 같은 내용)")
public record AppPointPolicyView(
        @Schema(description = "제목", example = "포인트 정책") String title,
        @Schema(description = "절 목록(id, title, lines: 문장, rows: 표(name, items), linkHref: 웹 경로·linkLabel, 없으면 null)")
        List<PointPolicySection.Section> sections) {
}
