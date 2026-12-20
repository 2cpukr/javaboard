package com.javaboard.dto.marketing;

import com.javaboard.dto.common.VisibleText;
import com.javaboard.domain.marketing.MarketingAudience;
import com.javaboard.domain.marketing.MarketingKind;
import com.javaboard.domain.member.MarketingChannel;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** A new site mailing (marketing or a notice) from the admin form. */
public record MarketingRequest(
        @Schema(description = "MARKETING(마케팅, 기본)·NOTICE(공지: 알림·쪽지만, 모든 회원, 수신거부 없음)", example = "NOTICE")
        MarketingKind kind,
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
        @VisibleText(message = "제목을 입력하세요.") @Size(max = 100, message = "제목은 100자 이하여야 합니다.")
        @Schema(description = "제목(광고면 관리자가 직접 \"(광고)\"를 붙임)", example = "(광고) 연말 이벤트")
        String title,
        @Schema(description = "웹편집기 문서(JSON)")
        String contentDoc,
        @Schema(description = "보낼 시각(서비스 시간대, 없으면 바로)", example = "2026-12-24T10:00")
        LocalDateTime sendAt,
        @Schema(description = "공지의 유효기간(서비스 시간대의 이 날이 지나면 회원에게서 지움, 없으면 계속 둠)", example = "2027-01-30")
        LocalDate expiresOn) {

    /** The longest body text. */
    public static final int MAX_CONTENT = 10_000;
}
