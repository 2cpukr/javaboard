package com.javaboard.controller.app.member;

import com.javaboard.dto.app.AppReportPage;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.report.MyReports;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** What the member reported, in the app as on the web (/my/reports). */
@RestController
@RequestMapping(value = "/api/v1/me", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - My activity", description = "회원 앱: 신고 내역")
public class AppMyReportsController {

    private final MyReports reports;

    public AppMyReportsController(MyReports reports) {
        this.reports = reports;
    }

    @GetMapping("/reports")
    @Operation(summary = "내 신고 내역", description = "내가 신고한 글·댓글·쪽지와 처리 상태, 새것부터 한 쪽 " + MyReports.PAGE_SIZE
            + "개(웹 /my/reports와 같음). 신고를 쓰는 곳이 없으면 404")
    public AppReportPage reports(@RequestParam(defaultValue = "1") int page,
                                 @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        if (!reports.open()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "신고를 사용하지 않습니다.");
        }
        return AppReportPage.of(reports.page(principal.getUserId(), page));
    }
}
