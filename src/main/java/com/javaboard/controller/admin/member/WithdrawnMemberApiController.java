package com.javaboard.controller.admin.member;

import com.javaboard.security.menu.AdminMenu;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.member.MemberPrivateInfo;
import com.javaboard.dto.member.MemberPurgeRequest;
import com.javaboard.service.member.MemberInfoViewService;
import com.javaboard.service.member.MemberPurgeService;
import com.javaboard.service.member.MemberRestoreService;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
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
    private final MemberRestoreService restores;
    private final MemberInfoViewService infoViews;

    public WithdrawnMemberApiController(MemberPurgeService service, MemberRestoreService restores,
                                        MemberInfoViewService infoViews) {
        this.service = service;
        this.restores = restores;
        this.infoViews = infoViews;
    }

    @PostMapping("/{id}/restore")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "탈퇴 회원 복구",
            description = "완전 삭제 전인 탈퇴 회원(관리자가 삭제했거나 본인이 탈퇴한 회원)을 정상 회원(ACTIVE)으로 되돌립니다. 계정·그룹·포인트·SNS 연동은 "
                    + "그대로 돌아오고, 탈퇴해 있던 동안 쌓이지 않은 알림·포인트는 돌아오지 않습니다. 감사 MEMBER_RESTORE. CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "204", description = "복구 성공")
    @ApiResponse(responseCode = "404", description = "회원 없음(관리자 계정 포함)",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "탈퇴 회원이 아니거나 이미 완전 삭제됨",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public void restore(@PathVariable Long id) {
        restores.restore(id);
    }

    @PostMapping(value = "/{id}/info", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "탈퇴 회원 정보 조회",
            description = "목록에서 가려 보이는 탈퇴 회원의 닉네임·아이디·이메일·마지막 로그인 IP를 보여 줍니다. 부를 때마다 관리자 감사 로그에 "
                    + "WITHDRAWN_MEMBER_INFO_VIEW(회원 번호만)를 남깁니다. 탈퇴 회원 메뉴의 관리 권한과 CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "200", description = "조회 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "탈퇴 회원 없음(관리자 계정·탈퇴하지 않은 회원 포함)",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "관리자마다 볼 수 있는 회원 수(1시간·하루, 회원과 탈퇴 회원 합쳐서)를 넘음",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public MemberPrivateInfo info(@PathVariable Long id) {
        return infoViews.withdrawn(id);
    }

    @PostMapping("/{id}/purge")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "탈퇴 회원 완전 삭제",
            description = "탈퇴 처리된 회원을 DB에서 지웁니다. 프로필·회원그룹 소속·이메일 인증·동의·OAuth 연결·포인트 기록이 함께 삭제되고, "
                    + "감사 로그·방문 기록은 회원 연결만 끊긴 채 남습니다. 되돌릴 수 없으며 같은 아이디·이메일로 다시 가입할 수 있게 됩니다. "
                    + "확인을 위해 그 회원의 아이디 전체를 함께 보냅니다. "
                    + "CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "204", description = "삭제 성공")
    @ApiResponse(responseCode = "400", description = "아이디가 없거나 그 회원의 아이디가 아님",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "관리자 권한 또는 유효한 CSRF 토큰 필요",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "회원 없음(관리자 계정 포함)",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "탈퇴 처리되지 않은 회원",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public void purge(@PathVariable Long id, @Valid @RequestBody MemberPurgeRequest request) {
        service.purge(id, request.username());
    }
}
