package com.javaboard.controller.admin.settings;

import com.javaboard.security.menu.AdminMenu;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.settings.SiteSettingResponse;
import com.javaboard.dto.settings.SiteSettingUpdateRequest;
import com.javaboard.dto.settings.SiteSettingValuesRequest;
import com.javaboard.service.settings.SettingScreenAccess;
import com.javaboard.service.settings.SiteSettingService;
import com.javaboard.service.settings.SiteSettingValuesService;
import com.javaboard.service.settings.SiteSettingWarnings;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@AdminMenu("settings")
@RestController
@RequestMapping("/api/admin/settings")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Site Settings", description = "사이트 설정 관리 API")
public class SiteSettingAdminController {

    private final SiteSettingService service;
    private final SiteSettingWarnings warnings;
    private final SettingScreenAccess screens;
    private final SiteSettingValuesService values;

    public SiteSettingAdminController(SiteSettingService service, SiteSettingWarnings warnings,
                                      SettingScreenAccess screens, SiteSettingValuesService values) {
        this.service = service;
        this.warnings = warnings;
        this.screens = screens;
        this.values = values;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "사이트 설정 전체 조회", description = "저장된 설정을 키 오름차순으로 반환합니다. 다른 관리자 화면에서 바꾸는 설정(page)은 그 메뉴를 볼 수 있을 때만, 최고 관리자만 바꾸는 설정은 최고 관리자에게만 들어 있습니다.")
    @ApiResponse(responseCode = "200", description = "조회 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", description = "인증 필요",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "관리자 권한 필요",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    public List<SiteSettingResponse> findAll() {
        return service.findAll();
    }

    @GetMapping(path = "/warnings", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "설정 값 경고 조회",
            description = "시스템 설정을 이 값으로 바꾸면 생길 일을 알려 주는 경고 문장들을 반환합니다(저장은 막지 않음).")
    @ApiResponse(responseCode = "200", description = "조회 성공(경고가 없으면 빈 목록)", useReturnTypeSchema = true)
    public List<String> warnings(@RequestParam String key, @RequestParam String value) {
        return screens.canSee(key) ? warnings.warnings(key, value) : List.of();
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "사이트 설정 수정 또는 등록",
            description = "설정 키가 있으면 갱신하고 없으면 등록합니다. 다른 관리자 화면에서 바꾸는 설정(page)은 그 메뉴의 관리 권한도 "
                    + "있어야 하고, 최고 관리자만 바꾸는 설정은 최고 관리자만 바꿉니다. 쓰기 요청에는 CSRF 토큰이 필요합니다.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = SiteSettingUpdateRequest.class))))
    @ApiResponse(responseCode = "200", description = "수정 또는 등록 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "잘못된 요청 본문 또는 필드 검증 실패(필드별 메시지는 errors에 포함)",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "인증 필요",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "관리자 권한 또는 유효한 CSRF 토큰 필요",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "데이터 무결성 충돌",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "415", description = "지원하지 않는 Content-Type",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    public SiteSettingResponse updateSetting(@Valid @RequestBody SiteSettingUpdateRequest request) {
        screens.requireChange(request.settingKey());
        return service.updateSetting(request);
    }

    @PutMapping(path = "/values", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "여러 설정 값을 한 번에 저장",
            description = "설정 화면의 저장 단추. 하나라도 저장할 수 없으면 모두 저장하지 않고, 그 이유를 errors의 settings[순서].settingValue로 알려 줍니다. "
                    + "권한은 하나씩 저장할 때와 같습니다.")
    @ApiResponse(responseCode = "204", description = "모두 저장함")
    @ApiResponse(responseCode = "400", description = "저장할 수 없는 값이 있음(아무것도 저장하지 않음)",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    public void saveValues(@Valid @RequestBody SiteSettingValuesRequest request) {
        values.save(request.settings());
    }
}
