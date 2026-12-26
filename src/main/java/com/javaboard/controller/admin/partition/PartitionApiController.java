package com.javaboard.controller.admin.partition;

import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.partition.PartitionAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu(PartitionAdminService.MENU)
@RestController
@RequestMapping("/api/admin/partitions")
@Tag(name = "Admin - DB Partitions", description = "DB 파티션 API (최고 관리자)")
public class PartitionApiController {

    private final PartitionAdminService service;

    public PartitionApiController(PartitionAdminService service) {
        this.service = service;
    }

    @DeleteMapping("/{table}/{month}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "월별 파티션 삭제", description = "월별 파티션 테이블의 지난 달(yyyyMM) 파티션을 그 안의 행과 함께 영구 삭제합니다. "
            + "이번 달·앞으로의 달, 지우면 안 되는 달(예: 남은 포인트가 있는 포인트 내역)은 409. "
            + "CSRF 토큰이 필요하고 PARTITION_DROP으로 감사 기록됩니다.")
    public void drop(@PathVariable String table, @PathVariable String month) {
        service.drop(table, month);
    }
}
