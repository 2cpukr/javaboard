package com.javaboard.controller.admin.analytics;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.analytics.GoogleAnalyticsAnswers.Consent;
import com.javaboard.dto.analytics.GoogleAnalyticsAnswers.Disconnected;
import com.javaboard.dto.analytics.GoogleAnalyticsPropertyRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.analytics.google.GoogleAnalyticsAccount;
import com.javaboard.service.analytics.google.GoogleAnalyticsScreen;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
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
    private final GoogleAnalyticsAccount account;
    private final GoogleAnalyticsTrip trip;

    public GoogleAnalyticsAdminController(GoogleAnalyticsScreen screen, GoogleAnalyticsAccount account, GoogleAnalyticsTrip trip) {
        this.screen = screen;
        this.account = account;
        this.trip = trip;
    }

    @PostMapping("/connection")
    @Operation(summary = "구글 계정 연결 시작", description = "구글의 로그인·허용 화면 주소를 줍니다. 허용하면 /admin/google-analytics/callback으로 돌아와 연결이 끝납니다.")
    @ApiResponse(responseCode = "200", description = "넘어갈 주소")
    @ApiResponse(responseCode = "400", description = "서버에 클라이언트 ID와 비밀값이 없음")
    public Consent connect(HttpServletRequest request) {
        if (!account.registered()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "서버에 구글 클라이언트 ID와 비밀값이 없습니다.");
        }
        return new Consent(account.consentUrl(trip.callback(request), trip.start(request)));
    }

    @DeleteMapping("/connection")
    @Operation(summary = "구글 계정 연결 끊기", description = "저장한 토큰과 속성 ID를 지우고 구글에도 알립니다(told: 구글이 받았는지).")
    @ApiResponse(responseCode = "200", description = "끊음")
    public Disconnected disconnect() {
        return new Disconnected(screen.disconnect());
    }

    @PutMapping(value = "/property", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "속성 ID 저장",
            description = "구글에 물어보아 볼 수 있는 속성일 때만 저장합니다(사이트 설정 analytics.property_id). 쓰기 요청에는 CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "204", description = "저장 성공")
    @ApiResponse(responseCode = "400", description = "숫자가 아니거나 구글이 보여 주지 않음(이유)")
    public void property(@Valid @RequestBody GoogleAnalyticsPropertyRequest request) {
        screen.choose(request.propertyId());
    }
}
