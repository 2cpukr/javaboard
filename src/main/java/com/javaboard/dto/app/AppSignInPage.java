package com.javaboard.dto.app;

import com.javaboard.service.member.signin.SignInHistory;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.data.domain.Page;

import java.util.List;

/** One page of the member's sign-ins and failed attempts of the last 90 days, newest first. */
@Schema(description = "내 로그인 기록(최근 90일, 새것부터)")
public record AppSignInPage(
        @Schema(description = "기록: time(서비스 시간대 표시용 글자), success, method(로그인 방법), result(성공 또는 실패 이유), "
                + "ipAddress, browser(브라우저·OS 요약)") List<SignInHistory.Entry> rows,
        long total, int page, int totalPages) {

    public static AppSignInPage of(Page<SignInHistory.Entry> rows) {
        return new AppSignInPage(rows.getContent(), rows.getTotalElements(), rows.getNumber() + 1,
                Math.max(rows.getTotalPages(), 1));
    }
}
