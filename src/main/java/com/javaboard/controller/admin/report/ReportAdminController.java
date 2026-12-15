package com.javaboard.controller.admin.report;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.report.ReportReasonsRequest;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.report.BoardReportQueryService;
import com.javaboard.service.report.ReportReasonAdminService;
import com.javaboard.service.report.ReportReasons;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu(BoardReportQueryService.MENU)
@RestController
@RequestMapping("/api/admin/reports/reasons")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Reports", description = "신고 항목 관리 API")
public class ReportAdminController {

    private final ReportReasons reasons;
    private final ReportReasonAdminService admin;

    public ReportAdminController(ReportReasons reasons, ReportReasonAdminService admin) {
        this.reasons = reasons;
        this.admin = admin;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "신고 항목 조회")
    @ApiResponse(responseCode = "200", description = "조회 성공", useReturnTypeSchema = true)
    public ReportReasonsRequest.Saved find() {
        return new ReportReasonsRequest.Saved(reasons.list());
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "신고 항목 수정",
            description = "회원이 신고할 때 고르는 항목을 바꿉니다(한 줄에 하나, " + ReportReasons.MAX_LENGTH + "자 이하, "
                    + ReportReasons.MAX_REASONS + "개까지). '기타'는 항상 마지막에 따로 표시됩니다. 이미 접수된 신고의 항목은 "
                    + "그대로 남습니다. 쓰기 요청에는 CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "200", description = "수정 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "너무 길거나 많은 항목",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    public ReportReasonsRequest.Saved update(@Valid @RequestBody ReportReasonsRequest request) {
        return new ReportReasonsRequest.Saved(admin.update(request.reasons()));
    }
}
