package com.javaboard.controller.admin.member;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.member.AdminEmailVerifiedRequest;
import com.javaboard.dto.member.AdminMemberAccountView;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.member.MemberAccountAdminService;
import com.javaboard.service.member.MemberSocialService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The account part of the admin member edit dialog: email verified state and SNS links. */
@AdminMenu("members")
@RestController
@RequestMapping("/api/admin/members/{id}")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Members", description = "회원 관리 API")
public class MemberAccountApiController {

    private final MemberAccountAdminService accounts;
    private final MemberSocialService socials;

    public MemberAccountApiController(MemberAccountAdminService accounts, MemberSocialService socials) {
        this.accounts = accounts;
        this.socials = socials;
    }

    @GetMapping(value = "/account", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "회원 계정 보기", description = "회원 정보 수정 창에 보일 이메일 인증 상태와 연동 SNS입니다.")
    @ApiResponse(responseCode = "200", description = "조회 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "회원 없음(관리자 계정 포함)",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public AdminMemberAccountView view(@PathVariable Long id) {
        return accounts.view(id);
    }

    @PutMapping(value = "/email-verified", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "이메일 인증 상태 변경",
            description = "회원의 이메일을 인증됨 또는 인증 안 됨으로 바꿉니다. 회원에게 알리지 않고 MEMBER_EMAIL_VERIFIED_SET으로 감사 기록됩니다. "
                    + "CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "200", description = "변경 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "회원 없음(관리자 계정 포함)",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public AdminMemberAccountView emailVerified(@PathVariable Long id, @Valid @RequestBody AdminEmailVerifiedRequest request) {
        return accounts.setEmailVerified(id, request.verified());
    }

    @DeleteMapping(value = "/social/{provider}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "SNS 연동 해제",
            description = "회원의 SNS 연동을 해제합니다. 비밀번호가 없는 회원의 마지막 SNS는 로그인할 방법이 없어지므로 400입니다. "
                    + "MEMBER_SOCIAL_ADMIN_UNLINK로 감사 기록됩니다. CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "200", description = "해제 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "마지막 로그인 방법",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "회원 없음 또는 연동되지 않은 SNS",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public AdminMemberAccountView unlink(@PathVariable Long id, @PathVariable String provider) {
        socials.unlinkByAdmin(id, provider);
        return accounts.view(id);
    }
}
