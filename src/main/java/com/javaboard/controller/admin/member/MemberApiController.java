package com.javaboard.controller.admin.member;

import com.javaboard.security.menu.AdminMenu;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.member.MemberCreateRequest;
import com.javaboard.dto.member.MemberGroupsUpdateRequest;
import com.javaboard.dto.member.MemberStatusUpdateRequest;
import com.javaboard.dto.member.MemberUpdateRequest;
import com.javaboard.dto.member.MemberView;
import com.javaboard.service.member.MemberAdminService;
import com.javaboard.service.member.MemberStatusAdminService;
import com.javaboard.dto.member.MemberPrivateInfo;
import com.javaboard.service.member.MemberInfoAdminService;
import com.javaboard.service.member.MemberInfoViewService;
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
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu("members")
@RestController
@RequestMapping("/api/admin/members")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Members", description = "회원 관리 API")
public class MemberApiController {

    private final MemberAdminService service;
    private final MemberStatusAdminService statuses;
    private final MemberInfoAdminService infoService;
    private final MemberInfoViewService infoViews;

    public MemberApiController(MemberAdminService service, MemberStatusAdminService statuses,
                               MemberInfoAdminService infoService,
                               MemberInfoViewService infoViews) {
        this.service = service;
        this.statuses = statuses;
        this.infoService = infoService;
        this.infoViews = infoViews;
    }

    @PostMapping(value = "/{id}/info", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "회원 정보 조회",
            description = "목록에서 가려 보이는 회원의 닉네임·아이디·이메일·마지막 로그인 IP를 보여 줍니다(\"개인정보 보기\"). "
                    + "부를 때마다 관리자 감사 로그에 MEMBER_INFO_VIEW(회원 번호만)를 남깁니다. 회원 관리 메뉴의 관리 권한과 CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "200", description = "조회 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "회원 없음(관리자 계정·탈퇴 회원 포함)",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "관리자마다 볼 수 있는 회원 수(1시간·하루, 회원과 탈퇴 회원 합쳐서)를 넘음",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public MemberPrivateInfo info(@PathVariable Long id) {
        return infoViews.member(id);
    }

    @PostMapping(value = "/{id}/info/edit", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "정보 수정 창에 보일 회원 정보 조회",
            description = "\"개인정보 보기\"와 같은 값을 정보 수정 창을 열 때 읽습니다. 저장하지 않아도 부를 때마다 관리자 감사 로그에 "
                    + "MEMBER_INFO_EDIT_VIEW(회원 번호만)를 남기고, 볼 수 있는 회원 수에 함께 셉니다.")
    @ApiResponse(responseCode = "200", description = "조회 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "회원 없음(관리자 계정·탈퇴 회원 포함)",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "관리자마다 볼 수 있는 회원 수를 넘음",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public MemberPrivateInfo infoToEdit(@PathVariable Long id) {
        return infoViews.toEdit(id);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "회원 수동 등록",
            description = "관리자가 회원을 등록합니다. 회원가입과 같은 규칙(형식, 아이디·이메일·닉네임 중복, 닉네임 금지어)으로 검사합니다. groupCodes로 활성 회원그룹을 여러 개 지정할 수 있고, 비우면 그룹 없이 등록합니다. "
                    + "비밀번호는 BCrypt로 저장됩니다. CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "201", description = "등록 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "필드 검증 실패 또는 사용할 수 없는 회원그룹",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "관리자 권한 또는 유효한 CSRF 토큰 필요",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "아이디·이메일·닉네임 중복",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public MemberView create(@Valid @RequestBody MemberCreateRequest request) {
        return service.create(request);
    }

    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "회원 정보 수정",
            description = "닉네임·이메일과, 보냈을 때 비밀번호를 바꿉니다. 아이디는 바꿀 수 없습니다. 회원가입과 같은 규칙(형식, 중복, 닉네임 금지어)으로 검사합니다. "
                    + "CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "200", description = "수정 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "필드 검증 실패 또는 금지어가 들어간 닉네임",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "회원 없음(관리자 계정 포함)",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "이메일·닉네임 중복 또는 탈퇴한 회원",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public MemberView update(@PathVariable Long id, @Valid @RequestBody MemberUpdateRequest request) {
        return infoService.update(id, request);
    }

    @PatchMapping(value = "/{id}/groups", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "회원그룹 변경",
            description = "보낸 활성 그룹 목록으로 회원의 그룹을 교체합니다(추가·삭제). 빈 목록이면 활성 그룹을 모두 뺍니다. 비활성 그룹 소속은 유지됩니다. CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "200", description = "변경 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "사용할 수 없는 회원그룹(없거나 비활성)",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "회원 없음(관리자 계정 포함)",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "탈퇴한 회원",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public MemberView updateGroups(@PathVariable Long id, @Valid @RequestBody MemberGroupsUpdateRequest request) {
        return service.updateGroups(id, request.groupCodes(), request.groupCodesBefore());
    }

    @PatchMapping(value = "/{id}/status", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "회원 상태 변경",
            description = "회원 상태를 ACTIVE 또는 BLOCKED로 바꿉니다. 차단된 회원은 로그인할 수 없습니다. BLOCKED는 이유(reason)와 기간(expiresOn 또는 noEnd=true)이 있어야 하고, "
                    + "expiresOn이 끝나면 서버가 저절로 풉니다. ACTIVE로 바꾸면 이유와 기간을 지웁니다. CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "200", description = "변경 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "지원하지 않는 상태, 이유나 기간 없음",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "회원 없음(관리자 계정 포함)",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "탈퇴한 회원",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public MemberView updateStatus(@PathVariable Long id, @Valid @RequestBody MemberStatusUpdateRequest request) {
        return statuses.updateStatus(id, request);
    }

    @DeleteMapping("/{id}/sign-in-lock")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "로그인 막힘 풀기",
            description = "비밀번호를 여러 번 틀려 잠깐 막힌 회원이 바로 다시 로그인할 수 있게 합니다. 관리자가 차단한 회원은 차단된 그대로입니다. CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "204", description = "풀기 성공(막히지 않은 회원도 같음)")
    @ApiResponse(responseCode = "404", description = "회원 없음(관리자 계정 포함)",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "탈퇴한 회원",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public void unlockSignIn(@PathVariable Long id) {
        statuses.unlockSignIn(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "회원 삭제(탈퇴 처리)",
            description = "회원을 탈퇴 상태(WITHDRAWN)로 바꿉니다. 로그인할 수 없고 회원 목록에서 빠지며, 데이터는 남아 같은 아이디·이메일·닉네임으로 다시 가입할 수 없습니다. "
                    + "완전 삭제는 탈퇴 회원 API(DELETE /api/admin/withdrawn-members/{id})로 합니다. CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "204", description = "탈퇴 처리 성공")
    @ApiResponse(responseCode = "403", description = "관리자 권한 또는 유효한 CSRF 토큰 필요",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "회원 없음(관리자 계정 포함)",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "이미 탈퇴한 회원",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public void withdraw(@PathVariable Long id) {
        statuses.withdraw(id);
    }
}
