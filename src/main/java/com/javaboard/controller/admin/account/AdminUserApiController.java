package com.javaboard.controller.admin.account;

import org.springframework.web.bind.annotation.RequestParam;
import com.javaboard.dto.common.NameCheck;
import com.javaboard.security.otp.OtpAccounts;

import com.javaboard.security.menu.AdminMenu;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.admin.AdminMenuPermissionsRequest;
import com.javaboard.dto.admin.AdminMenuPermissionsView;
import com.javaboard.dto.admin.AdminStandingRequest;
import com.javaboard.dto.admin.AdminUserAppointRequest;
import com.javaboard.dto.admin.AdminUserCreateRequest;
import com.javaboard.dto.admin.AdminUserUpdateRequest;
import com.javaboard.dto.admin.AdminUserView;
import com.javaboard.service.admin.AdminPermissionService;
import com.javaboard.service.admin.AdminStandingService;
import com.javaboard.service.admin.AdminUserService;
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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu("users")
@RestController
@RequestMapping("/api/admin/users")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Admin Users", description = "관리자 계정 관리 API")
public class AdminUserApiController {

    private final AdminUserService service;
    private final AdminPermissionService permissions;
    private final OtpAccounts otpAccounts;
    private final AdminStandingService standing;

    public AdminUserApiController(AdminUserService service, AdminPermissionService permissions, OtpAccounts otpAccounts,
                                  AdminStandingService standing) {
        this.service = service;
        this.permissions = permissions;
        this.otpAccounts = otpAccounts;
        this.standing = standing;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(AdminRoles.HAS_SUPER_ADMIN_ROLE)
    @Operation(summary = "신규 관리자 등록",
            description = "최고 관리자만 호출할 수 있습니다. 새 계정은 ADMIN 역할로 만들어지며 비밀번호는 BCrypt로 저장됩니다. CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "201", description = "등록 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "필드 검증 실패(필드별 메시지는 errors에 포함)",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "최고 관리자 권한 또는 유효한 CSRF 토큰 필요",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "아이디·이메일 중복",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public AdminUserView create(@Valid @RequestBody AdminUserCreateRequest request) {
        return service.create(request);
    }

    @GetMapping(value = "/appoint/check", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize(AdminRoles.HAS_SUPER_ADMIN_ROLE)
    @Operation(summary = "지정할 회원 확인", description = "이 닉네임의 회원을 관리자로 지정할 수 있는지. 안 되면 refused에 이유, 되면 null.")
    public NameCheck checkAppointee(@RequestParam String nickname) {
        return NameCheck.of(() -> service.requireAppointable(nickname));
    }

    @PostMapping(value = "/appoint", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(AdminRoles.HAS_SUPER_ADMIN_ROLE)
    @Operation(summary = "회원을 관리자로 지정",
            description = "최고 관리자만 호출할 수 있습니다. 활동 중인 회원을 ADMIN으로 지정합니다(메뉴 권한은 따로 줌). 회원으로도 그대로 활동하고, "
                    + "관리자 화면은 같은 아이디·비밀번호로 관리자 로그인에서 들어옵니다. 해제(DELETE)하면 회원으로 돌아갑니다. CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "201", description = "지정 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "활동 중인 회원 없음",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "이미 관리자",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public AdminUserView appoint(@Valid @RequestBody AdminUserAppointRequest request) {
        return service.appoint(request);
    }

    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize(AdminRoles.HAS_SUPER_ADMIN_ROLE)
    @Operation(summary = "관리자 정보 수정",
            description = "최고 관리자만 호출할 수 있습니다. 이메일과 비밀번호만 바꿀 수 있고 아이디·역할은 바꿀 수 없습니다. "
                    + "비밀번호를 비우면 기존 비밀번호를 유지합니다. 최고 관리자 계정은 본인만 수정할 수 있습니다. CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "200", description = "수정 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "필드 검증 실패(필드별 메시지는 errors에 포함)",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "다른 최고 관리자 계정, 최고 관리자 권한 또는 CSRF 토큰 필요",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "관리자 계정 없음",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "이메일 중복",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public AdminUserView update(@PathVariable Long id, @Valid @RequestBody AdminUserUpdateRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(AdminRoles.HAS_SUPER_ADMIN_ROLE)
    @Operation(summary = "관리자 삭제",
            description = "최고 관리자만 호출할 수 있습니다. 등록한 관리자는 계정을 탈퇴(WITHDRAWN)·비활성 처리하는 소프트 삭제, 회원에서 지정한 관리자는 관리자만 해제하고 회원으로 남깁니다. 최고 관리자 계정은 삭제할 수 없습니다. CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "204", description = "삭제 성공")
    @ApiResponse(responseCode = "403", description = "보호된 계정(최고 관리자), 최고 관리자 권한 또는 CSRF 토큰 필요",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "관리자 계정 없음",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }

    @PutMapping(value = "/{id}/standing", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(AdminRoles.HAS_SUPER_ADMIN_ROLE)
    @Operation(summary = "관리자 역할·활성 바꾸기",
            description = "최고 관리자만 호출할 수 있습니다. 등록 관리자·최고 관리자의 역할(ADMIN·SUPER_ADMIN)과 활성을 바꿉니다. "
                    + "본인 계정과 지정 관리자는 안 됩니다. 역할이 바뀌면 그 계정의 열린 로그인은 다음 요청에서 끝납니다. "
                    + "ADMIN_USER_STANDING으로 감사 기록됩니다. CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "204", description = "바꿈")
    @ApiResponse(responseCode = "400", description = "본인 계정, 지정 관리자, 값 없음",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "관리자 계정 없음",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public void changeStanding(@PathVariable Long id, @Valid @RequestBody AdminStandingRequest request) {
        standing.change(id, request);
    }

    @DeleteMapping("/{id}/otp")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(AdminRoles.HAS_SUPER_ADMIN_ROLE)
    @Operation(summary = "관리자 OTP 초기화",
            description = "최고 관리자만 호출할 수 있습니다. 휴대폰을 잃은 관리자의 OTP와 복구 코드를 지웁니다. "
                    + "관리자 OTP 필수가 켜져 있으면 다음 로그인 때 다시 등록합니다. ADMIN_OTP_RESET으로 감사 기록됩니다. CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "204", description = "초기화 성공")
    @ApiResponse(responseCode = "404", description = "관리자 계정 없음",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public void resetOtp(@PathVariable Long id) {
        otpAccounts.reset(id);
    }

    @GetMapping(value = "/{id}/menu-permissions", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize(AdminRoles.HAS_SUPER_ADMIN_ROLE)
    @Operation(summary = "관리자 메뉴 권한 조회",
            description = "최고 관리자만 호출할 수 있습니다. 관리자(ADMIN)의 메뉴별 권한(NONE·READ·MANAGE)을 돌려줍니다. "
                    + "최고 관리자 계정은 항상 모든 권한이라 400입니다.")
    public AdminMenuPermissionsView menuPermissions(@PathVariable Long id) {
        return permissions.view(id);
    }

    @PutMapping(value = "/{id}/menu-permissions", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize(AdminRoles.HAS_SUPER_ADMIN_ROLE)
    @Operation(summary = "관리자 메뉴 권한 저장",
            description = "최고 관리자만 호출할 수 있습니다. 메뉴 키별 NONE·READ·MANAGE 전체로 바꾸며 빠진 메뉴는 NONE입니다. "
                    + "ADMIN_PERMISSION_UPDATE로 감사 기록됩니다. CSRF 토큰이 필요합니다.")
    public AdminMenuPermissionsView updateMenuPermissions(@PathVariable Long id,
                                                          @Valid @RequestBody AdminMenuPermissionsRequest request) {
        return permissions.update(id, request.menus());
    }
}
