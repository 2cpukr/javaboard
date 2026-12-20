package com.javaboard.controller.admin.member;

import com.javaboard.security.menu.AdminMenu;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.member.MemberGroupAdminView;
import com.javaboard.dto.member.MemberGroupCreateRequest;
import com.javaboard.dto.member.MemberGroupUpdateRequest;
import com.javaboard.service.member.MemberGroupAdminService;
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
import com.javaboard.dto.common.MoveDirection;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu("member-groups")
@RestController
@RequestMapping("/api/admin/member-groups")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Member Groups", description = "회원그룹 관리 API")
public class MemberGroupApiController {

    private final MemberGroupAdminService service;

    public MemberGroupApiController(MemberGroupAdminService service) {
        this.service = service;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "회원그룹 등록", description = "코드는 등록 후 바꿀 수 없습니다. CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "201", description = "등록 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "필드 검증 실패",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "코드·이름 중복",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public MemberGroupAdminView create(@Valid @RequestBody MemberGroupCreateRequest request) {
        return service.create(request);
    }

    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "회원그룹 수정",
            description = "이름·설명·활성 여부를 바꿉니다. 비활성 그룹은 새로 부여할 수 없고, 이미 가진 회원은 그대로 유지합니다. CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "200", description = "수정 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "회원그룹 없음",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "이름 중복",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public MemberGroupAdminView update(@PathVariable Long id, @Valid @RequestBody MemberGroupUpdateRequest request) {
        return service.update(id, request);
    }

    @PatchMapping(value = "/{id}/place", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "회원그룹 순서 바꾸기",
            description = "direction(UP·DOWN)으로 목록에서 한 칸 옮깁니다. 이미 맨 위·맨 아래면 그대로입니다. CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "204", description = "옮김")
    @ApiResponse(responseCode = "400", description = "direction 없음",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "회원그룹 없음",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public void place(@PathVariable Long id, @Valid @RequestBody MoveRequest request) {
        service.move(id, request.direction());
    }

    /** One place up or down in the group list. */
    public record MoveRequest(@NotNull(message = "옮길 방향(UP·DOWN)을 정하세요.") MoveDirection direction) {
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "회원그룹 삭제", description = "소속 회원이 없는 그룹만 삭제할 수 있습니다. CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "204", description = "삭제 성공")
    @ApiResponse(responseCode = "404", description = "회원그룹 없음",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "소속 회원이 있는 그룹",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
