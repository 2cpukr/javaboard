package com.javaboard.controller.admin.analytics;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.analytics.VisitSidebarRequest;
import com.javaboard.dto.settings.SiteSettingUpdateRequest;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.analytics.DailyVisitors;
import com.javaboard.service.settings.SiteSettingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@AdminMenu("visit-stats")
@RestController
@RequestMapping("/api/admin/visit-stats")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Visit statistics", description = "방문자 통계 설정 API")
public class VisitStatsAdminController {

    private final SiteSettingService settings;

    public VisitStatsAdminController(SiteSettingService settings) {
        this.settings = settings;
    }

    @PutMapping(value = "/sidebar", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "사이드바 방문자 수 표시 설정",
            description = "공개 화면 사이드바에 오늘·이번 달 방문자 수를 보여 줄지 정합니다(사이트 설정 visit.show_in_sidebar). "
                    + "쓰기 요청에는 CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "200", description = "저장 성공", useReturnTypeSchema = true)
    public Map<String, Boolean> sidebar(@Valid @RequestBody VisitSidebarRequest request) {
        settings.updateSetting(new SiteSettingUpdateRequest(DailyVisitors.SIDEBAR_KEY, String.valueOf(request.show()),
                "BOOLEAN", null));
        return Map.of("show", request.show());
    }
}
