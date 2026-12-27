package com.javaboard.controller.app.board;

import com.javaboard.service.request.CheckedForms;
import com.javaboard.domain.report.ReportTarget;
import com.javaboard.dto.report.ReportForm;
import com.javaboard.dto.report.ReportTargetView;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.report.BoardReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Reporting a post or a comment from the app, as on the web's report page ({@link BoardReportService}): the board
 * must use reports, one report per member and target (409), one of the administrators' reasons or "기타" with text.
 */
@RestController
@RequestMapping(value = "/api/v1/boards/{code}/articles/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - Reports", description = "회원 앱: 글·댓글 신고")
public class AppReportController {

    /** The paths that need a signed-in member although they are reads under the boards (see SecurityConfig). */
    public static final String[] READ_PATHS = {"/api/v1/boards/*/articles/*/report",
            "/api/v1/boards/*/articles/*/comments/*/report"};

    private final BoardAccess access;
    private final BoardReportService reports;
    private final CheckedForms forms;

    public AppReportController(BoardAccess access, BoardReportService reports, CheckedForms forms) {
        this.access = access;
        this.reports = reports;
        this.forms = forms;
    }

    @GetMapping("/report")
    @Operation(summary = "글 신고 화면 정보", description = "대상 요약, 신고 항목(\"기타\" 제외 — 기타는 사유 필수), 이미 신고했는지")
    public ReportTargetView article(@PathVariable String code, @PathVariable Long id,
                                    @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        return target(code, id, null, principal, authentication);
    }

    @GetMapping("/comments/{commentId}/report")
    @Operation(summary = "댓글 신고 화면 정보")
    public ReportTargetView comment(@PathVariable String code, @PathVariable Long id, @PathVariable Long commentId,
                                    @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        return target(code, id, commentId, principal, authentication);
    }

    @PostMapping(value = "/report", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "글 신고", description = "reason(신고 항목 또는 \"기타\"), detail(기타면 필수, 500자). 이미 신고했으면 409")
    public void reportArticle(@PathVariable String code, @PathVariable Long id, @RequestBody ReportForm form,
                              @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        report(code, id, null, form, principal, authentication);
    }

    @PostMapping(value = "/comments/{commentId}/report", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "댓글 신고")
    public void reportComment(@PathVariable String code, @PathVariable Long id, @PathVariable Long commentId,
                              @RequestBody ReportForm form, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                              Authentication authentication) {
        report(code, id, commentId, form, principal, authentication);
    }

    private ReportTargetView target(String code, Long id, Long commentId, DatabaseUserPrincipal principal,
                                    Authentication authentication) {
        var board = access.open(code);
        return reports.target(board, id, commentId, principal.getUserId(), access.permissions(authentication, board));
    }

    private void report(String code, Long id, Long commentId, ReportForm form, DatabaseUserPrincipal principal,
                        Authentication authentication) {
        var board = access.open(code);
        try {
            reports.report(board, id, commentId, principal.getUserId(), forms.checked(form),
                    access.permissions(authentication, board));
        } catch (DataIntegrityViolationException e) {
            // A double tap raced its own first report, which was kept.
            throw BoardReportService.alreadyReported(commentId == null ? ReportTarget.ARTICLE : ReportTarget.COMMENT);
        }
    }
}
