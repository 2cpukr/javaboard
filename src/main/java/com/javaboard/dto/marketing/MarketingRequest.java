package com.javaboard.dto.marketing;

import com.javaboard.dto.common.PlainText;
import com.javaboard.domain.marketing.MarketingAudience;
import com.javaboard.domain.member.MarketingChannel;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/** A new marketing mailing from the admin form. */
public record MarketingRequest(
        @NotNull(message = "보낼 방법을 고르세요.")
        @Schema(description = "EMAIL·SMS·NOTIFICATION·MESSAGE (보내는 기능이 있는 방법만)", example = "MESSAGE")
        MarketingChannel channel,
        @NotNull(message = "받을 사람을 고르세요.")
        @Schema(description = "ALL(전체)·LEVEL(회원 레벨 이상)·GROUP(회원 그룹)", example = "ALL")
        MarketingAudience audience,
        @Schema(description = "LEVEL일 때 이 레벨 이상", example = "3")
        Integer minLevel,
        @Schema(description = "GROUP일 때 회원 그룹 번호", example = "1")
        Long groupId,
        @PlainText(message = "닉네임에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
        @Size(max = 50, message = "보내는 회원 닉네임은 50자 이하여야 합니다.")
        @Schema(description = "MESSAGE일 때 쪽지를 보내는 회원 계정의 닉네임", example = "운영자")
        String senderNickname,
        @NotBlank(message = "제목을 입력하세요.") @Size(max = 100, message = "제목은 100자 이하여야 합니다.")
        @Schema(description = "제목(광고면 관리자가 직접 \"(광고)\"를 붙임)", example = "(광고) 연말 이벤트")
        String title,
        @Schema(description = "웹편집기 문서(JSON)")
        String contentDoc,
        @Schema(description = "보낼 시각(서비스 시간대, 없으면 바로)", example = "2026-12-24T10:00")
        LocalDateTime sendAt) {

    /** The longest body text. */
    public static final int MAX_CONTENT = 10_000;
}
