package com.javaboard.controller.admin.member;

import com.javaboard.security.menu.AdminMenu;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.service.member.MemberPurgeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu("withdrawn-members")
@RestController
@RequestMapping("/api/admin/withdrawn-members")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Withdrawn members", description = "탈퇴 회원 관리 API")
public class WithdrawnMemberApiController {

    private final MemberPurgeService service;

    public WithdrawnMemberApiController(MemberPurgeService service) {
        this.service = service;
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "탈퇴 회원 완전 삭제",
            description = "탈퇴 처리된 회원을 DB에서 지웁니다. 프로필·회원그룹 소속·이메일 인증·동의·OAuth 연결·포인트 기록이 함께 삭제되고, "
                    + "감사 로그·방문 기록은 회원 연결만 끊긴 채 남습니다. 되돌릴 수 없으며 같은 아이디·이메일·닉네임으로 다시 가입할 수 있게 됩니다. "
                    + "CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "204", description = "삭제 성공")
    @ApiResponse(responseCode = "403", description = "관리자 권한 또는 유효한 CSRF 토큰 필요",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "회원 없음(관리자 계정 포함)",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "탈퇴 처리되지 않은 회원",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public void purge(@PathVariable Long id) {
        service.purge(id);
    }
}
