package com.javaboard.dto.app;

import com.javaboard.dto.board.GuestInquiryForm;
import io.swagger.v3.oas.annotations.media.Schema;

/** A member's 상담 문의 from the app, checked as the web's form ({@link GuestInquiryForm}). */
@Schema(description = "상담 문의")
public record AppInquiryRequest(
        String title,
        @Schema(description = "이름(30자까지)") String name,
        @Schema(description = "전화번호(010-1234-5678)나 이메일") String contact,
        @Schema(description = "일반 텍스트") String content,
        @Schema(description = "개인정보 수집·이용 동의(true여야 함)") Boolean agreeInquiry) {

    public GuestInquiryForm toForm() {
        var form = new GuestInquiryForm();
        form.setTitle(title);
        form.setContent(content);
        form.getExtras().put("name", name);
        form.getExtras().put("contact", contact);
        form.setAgreeInquiry(Boolean.TRUE.equals(agreeInquiry));
        return form;
    }
}
