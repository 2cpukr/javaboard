package com.javaboard.controller.admin.report;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.report.ReportStatusRequest;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.report.BoardReportQueryService;
import com.javaboard.service.report.ReportHandlingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Handling a report from the reports screen: its status (미처리, 처리 완료, 조치 불필요, 보류) and 허위신고. */
@AdminMenu(BoardReportQueryService.MENU)
@RestController
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Reports", description = "신고 항목 관리 API")
public class ReportStatusAdminController {

    private final ReportHandlingService handling;

    public ReportStatusAdminController(ReportHandlingService handling) {
        this.handling = handling;
    }

    @PutMapping(value = "/api/admin/reports/{id}/status", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "신고 처리 상태 변경",
            description = "신고의 처리 상태(OPEN 미처리, DONE 처리 완료, NO_ACTION 조치 불필요, ON_HOLD 보류)를 바꿉니다. "
                    + "같은 글·댓글에 대한 신고는 모두 함께 바뀌고, 처리한 관리자와 시각이 남습니다. "
                    + "쓰기 요청에는 CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "200", description = "변경 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "없는 신고",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    public ReportStatusRequest.Saved update(@PathVariable Long id, @Valid @RequestBody ReportStatusRequest request) {
        int changed = handling.setByAdministrator(id, request.status());
        return new ReportStatusRequest.Saved(request.status(), request.status().label(), changed);
    }

    /** Whether a report is false (허위신고), as the reports screen's button sends it. */
    public record FalseRequest(boolean falseReport) {
    }

    @PutMapping(value = "/api/admin/reports/{id}/false", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "허위신고 표시",
            description = "신고 하나를 허위신고로 표시하거나(falseReport true) 표시를 풉니다. 허위신고는 신고한 회원의 경고로 "
                    + "세어 사이트 설정 기간 동안 일정 횟수가 되면 신고를 막습니다. 처리 상태는 바뀌지 않습니다.")
    @ApiResponse(responseCode = "200", description = "변경 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "없는 신고",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    public FalseRequest markFalse(@PathVariable Long id, @RequestBody FalseRequest request) {
        handling.markFalseByAdministrator(id, request.falseReport());
        return request;
    }

    /** Whether what was reported is closed as secret, as the reports screen's buttons send it. */
    public record ClosedRequest(boolean closed) {
    }

    @PutMapping(value = "/api/admin/reports/{id}/closed", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "신고된 것을 비밀로 닫기, 다시 열기",
            description = "게시판 밖의 신고 대상(A vs B에 올린 vs)을 지우지 않고 비밀로 닫거나(closed true) 다시 엽니다. 닫으면 신고는 "
                    + "처리 완료, 다시 열면 조치 불필요가 됩니다.")
    @ApiResponse(responseCode = "200", description = "변경 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "닫거나 열 수 없는 신고",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    public ClosedRequest close(@PathVariable Long id, @RequestBody ClosedRequest request) {
        handling.closeByAdministrator(id, request.closed());
        return request;
    }
}
