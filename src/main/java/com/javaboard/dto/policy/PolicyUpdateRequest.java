package com.javaboard.dto.policy;

import com.javaboard.dto.common.PlainText;
import com.javaboard.service.policy.PolicyDocuments;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "약관·방침 본문 수정 요청")
public record PolicyUpdateRequest(
        @PlainText(multiline = true, message = "본문에 입력할 수 없는 문자(제어 문자)가 들어 있습니다.")
        @NotNull @Size(max = PolicyDocuments.MAX_LENGTH, message = "본문은 30,000자까지 입력할 수 있습니다.")
        @Schema(description = "일반 텍스트 본문. 줄바꿈이 그대로 표시되며 HTML은 글자로 표시됩니다. 빈 문자열이면 공개 화면에 '아직 등록되지 않았습니다'가 나옵니다.")
        String content
) {
}
