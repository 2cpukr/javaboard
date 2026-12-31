package com.javaboard.controller.admin.analytics;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.analytics.GoogleAnalyticsPropertyRequest;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.analytics.google.GoogleAnalyticsScreen;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu("google-analytics")
@RestController
@RequestMapping("/api/admin/google-analytics")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Google Analytics", description = "구글 애널리틱스 연결 API")
public class GoogleAnalyticsAdminController {

    private final GoogleAnalyticsScreen screen;

    public GoogleAnalyticsAdminController(GoogleAnalyticsScreen screen) {
        this.screen = screen;
    }

    @PutMapping(value = "/property", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "속성 ID 저장",
            description = "구글에 물어보아 볼 수 있는 속성일 때만 저장합니다(사이트 설정 analytics.property_id). 쓰기 요청에는 CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "204", description = "저장 성공")
    @ApiResponse(responseCode = "400", description = "숫자가 아니거나 구글이 보여 주지 않음(이유)")
    public void property(@Valid @RequestBody GoogleAnalyticsPropertyRequest request) {
        screen.connect(request.propertyId());
    }
}
