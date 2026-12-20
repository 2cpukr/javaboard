package com.javaboard.dto.app;

import com.javaboard.service.report.MyReports;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.data.domain.Page;

import java.util.List;

/** One page of the member's own reports for the app (the web's /my/reports). */
@Schema(description = "내 신고 내역 한 페이지")
public record AppReportPage(List<Row> rows, long total, int page, int totalPages) {

    public record Row(
            @Schema(example = "댓글") String kind,
            @Schema(description = "신고할 때 남은 대상 요약") String summary,
            String reason,
            @Schema(example = "처리 완료") String status,
            @Schema(description = "아직 처리 전") boolean open,
            String time,
            @Schema(description = "대상이 있는 곳(없으면 null)") AppDestination target) {
    }

    public static AppReportPage of(Page<MyReports.Row> rows) {
        return new AppReportPage(rows.getContent().stream()
                .map(row -> new Row(row.kind(), row.summary(), row.reason(), row.status(), row.open(), row.time(),
                        row.href() == null ? null : AppDestination.of(row.href())))
                .toList(), rows.getTotalElements(), rows.getNumber() + 1, rows.getTotalPages());
    }
}
