package com.javaboard.controller.admin.member;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.member.AdminMemberProfileRequest;
import com.javaboard.dto.member.AdminMemberProfileView;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.member.MemberProfileAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The profile part of the admin member edit dialog: profile text, signature and nickname icon. */
@AdminMenu("members")
@RestController
@RequestMapping("/api/admin/members/{id}/profile")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Members", description = "회원 관리 API")
public class MemberProfileApiController {

    private final MemberProfileAdminService service;

    public MemberProfileApiController(MemberProfileAdminService service) {
        this.service = service;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "회원 프로필 보기", description = "회원 정보 수정 창에 보일 자기소개·서명·닉네임 아이콘입니다.")
    @ApiResponse(responseCode = "200", description = "조회 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "회원 없음(관리자 계정 포함)",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public AdminMemberProfileView view(@PathVariable Long id) {
        return service.view(id);
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "회원 프로필 수정",
            description = "신고된 부적절한 내용을 지우려고 자기소개·서명을 고치고(null이면 그대로), removeIcon이면 닉네임 아이콘을 지웁니다. "
                    + "회원에게 알리지 않고, 감사 로그에는 바뀐 항목 이름만 남깁니다. CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "200", description = "수정 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "글자 수 초과",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "회원 없음(관리자 계정 포함)",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public AdminMemberProfileView edit(@PathVariable Long id, @RequestBody AdminMemberProfileRequest request) {
        return service.edit(id, request);
    }
}
