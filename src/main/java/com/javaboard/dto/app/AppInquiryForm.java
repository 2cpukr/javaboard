package com.javaboard.dto.app;

import com.javaboard.dto.board.GuestInquiryForm;
import com.javaboard.dto.policy.PolicyDocumentView;
import io.swagger.v3.oas.annotations.media.Schema;

/** What the app's 상담 문의 form starts with: the member's nickname and email, the board's write template and the consent. */
@Schema(description = "상담 문의 폼의 처음 값과 동의서")
public record AppInquiryForm(
        @Schema(description = "이름(처음 값은 닉네임, 30자까지)") String name,
        @Schema(description = "연락처(처음 값은 이메일; 전화번호나 이메일, 100자까지)") String contact,
        @Schema(description = "내용의 처음 글(게시판의 글쓰기 양식, 없으면 빈 글자)") String content,
        @Schema(description = "개인정보 수집·이용 동의서. null이면 아직 준비되지 않아 문의를 받지 않음") Consent consent) {

    public record Consent(String title, String content, @Schema(description = "마지막으로 바뀐 날(yyyy-MM-dd)") String updatedAt) {
    }

    public static AppInquiryForm of(GuestInquiryForm blank, PolicyDocumentView consent) {
        return new AppInquiryForm(blank.getExtras().get("name"), blank.getExtras().get("contact"), blank.getContent(),
                consent == null ? null : new Consent(consent.title(), consent.content(), consent.updatedAt()));
    }
}
