package com.javaboard.dto.report;

import com.javaboard.dto.common.PlainText;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

@Schema(description = "신고 항목 수정 요청")
public record ReportReasonsRequest(
        @PlainText(multiline = true, message = "신고 항목에 입력할 수 없는 문자(제어 문자)가 들어 있습니다.")
        @NotNull(message = "신고 항목을 입력하세요.") @Size(max = 2000, message = "신고 항목이 너무 깁니다.")
        @Schema(description = "한 줄에 하나씩, 보이는 순서대로. '기타'는 항상 따로 표시되므로 넣지 않습니다.", example = "스팸·광고\n욕설·비방")
        String reasons
) {
    @Schema(description = "저장된 신고 항목('기타' 제외)")
    public record Saved(List<String> reasons) {
    }
}
