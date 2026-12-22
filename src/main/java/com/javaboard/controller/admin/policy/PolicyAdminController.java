package com.javaboard.controller.admin.policy;

import com.javaboard.security.menu.AdminMenu;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.policy.PolicyDocumentView;
import com.javaboard.dto.policy.PolicyEnabledRequest;
import com.javaboard.dto.policy.PolicyAdminState;
import com.javaboard.dto.policy.PolicyPublishRequest;
import com.javaboard.dto.policy.PolicyUpdateRequest;
import com.javaboard.dto.policy.PolicyVersionContent;
import com.javaboard.service.policy.PolicyDocumentService;
import com.javaboard.service.policy.PolicyHistory;
import com.javaboard.service.policy.PolicyPublishing;
import com.javaboard.exception.BusinessException;
import org.springframework.http.HttpStatus;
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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@AdminMenu("policies")
@RestController
@RequestMapping("/api/admin/policies")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Policies", description = "이용약관·개인정보처리방침·동의서 관리 API")
public class PolicyAdminController {

    private final PolicyDocumentService policies;
    private final PolicyPublishing publishing;
    private final PolicyHistory history;

    public PolicyAdminController(PolicyDocumentService policies, PolicyPublishing publishing, PolicyHistory history) {
        this.policies = policies;
        this.publishing = publishing;
        this.history = history;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "약관·방침 전체 조회")
    @ApiResponse(responseCode = "200", description = "조회 성공", useReturnTypeSchema = true)
    public List<PolicyDocumentView> findAll() {
        return policies.all();
    }

    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "약관·방침 초안 저장",
            description = "문서의 초안(관리자만 봄, 문서마다 하나)을 덮어씁니다. 공개 화면은 바뀌지 않고, 게시해야 공식 문서가 됩니다. "
                    + "일반 텍스트이며 최대 30,000자입니다. 쓰기 요청에는 CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "200", description = "저장 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "본문이 없거나 너무 김",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "없는 문서",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    public PolicyAdminState saveDraft(@PathVariable String id, @Valid @RequestBody PolicyUpdateRequest request) {
        publishing.saveDraft(id, request.content());
        return state(id);
    }

    @PostMapping(value = "/{id}/publish", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "약관·방침 게시",
            description = "저장된 초안을 공식 문서로 게시합니다. 시행일이 없거나 오늘 이전이면 바로, 그 뒤면 그날 0시(사이트 시간대)부터이고 "
                    + "그때까지 공개 화면은 지금 공식본 그대로입니다. 이미 예약된 게시는 새 초안으로 바뀝니다. 바뀐 공식본은 이전 버전으로 남습니다.")
    @ApiResponse(responseCode = "200", description = "게시 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "저장된 초안이 없거나 게시된 것과 같음",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    public PolicyAdminState publish(@PathVariable String id, @Valid @RequestBody PolicyPublishRequest request) {
        publishing.publish(id, request.effectiveDate());
        return state(id);
    }

    @GetMapping(value = "/{id}/official", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "약관·방침 지금 공식본 조회", description = "오타 수정 칸에 불러올 지금 공식본입니다(초안이 아님).")
    @ApiResponse(responseCode = "200", description = "조회 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "없는 문서",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    public PolicyDocumentView official(@PathVariable String id) {
        return policies.find(id).orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, PolicyDocumentService.NOT_FOUND));
    }

    @PostMapping(value = "/{id}/typo", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "약관·방침 오타 수정",
            description = "버전 목록의 현재 줄 아래에서 고친 지금 공식본으로 공식본을 바로 고칩니다. 초안은 그대로입니다. 시행일·버전은 그대로이고 "
                    + "이전 버전을 남기지 않으며, 감사 로그에 누가·언제만 남습니다.")
    @ApiResponse(responseCode = "200", description = "수정 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "게시된 문서가 없거나, 고친 곳이 없거나, 본문이 너무 김",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    public PolicyAdminState fixTypo(@PathVariable String id, @Valid @RequestBody PolicyUpdateRequest request) {
        publishing.fixTypo(id, request.content());
        return state(id);
    }

    @DeleteMapping(value = "/{id}/scheduled", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "약관·방침 예약 게시 취소", description = "시행일 전인 예약 게시를 없앱니다. 지금 공식본은 그대로입니다.")
    @ApiResponse(responseCode = "200", description = "취소 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "예약된 게시가 없음",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    public PolicyAdminState cancelScheduled(@PathVariable String id) {
        publishing.cancelScheduled(id);
        return state(id);
    }

    @GetMapping(value = "/{id}/versions/{versionId}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "약관·방침 버전 본문 조회", description = "이전 버전이나 예약된 버전의 본문을 읽습니다.")
    @ApiResponse(responseCode = "200", description = "조회 성공", useReturnTypeSchema = true)
    public PolicyVersionContent version(@PathVariable String id, @PathVariable long versionId) {
        return history.content(id, versionId);
    }

    @DeleteMapping(value = "/{id}/versions/{versionId}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "약관·방침 이전 버전 삭제", description = "다른 본으로 바뀐 이전 버전만 지웁니다. 지금 공식본·예약은 지울 수 없습니다.")
    @ApiResponse(responseCode = "200", description = "삭제 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "이전 버전이 아님",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    public PolicyAdminState deleteVersion(@PathVariable String id, @PathVariable long versionId) {
        publishing.deleteVersion(id, versionId);
        return state(id);
    }

    @PutMapping(value = "/{id}/enabled", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "선택 동의 사용 여부 변경",
            description = "선택 동의(marketing, third_party)를 회원 가입과 회원정보 수정에서 받을지 정합니다. 끄면 새로 받지 않고 "
                    + "이미 받은 동의 기록은 그대로 둡니다. SITE_SETTING_UPDATE로 감사 기록됩니다. CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "200", description = "변경 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "선택 동의가 아닌 문서",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "없는 문서",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    public PolicyDocumentView setEnabled(@PathVariable String id, @Valid @RequestBody PolicyEnabledRequest request) {
        return policies.setEnabled(id, request.enabled());
    }

    private PolicyAdminState state(String id) {
        var view = policies.find(id).orElseThrow();
        return history.adminStates(List.of(view)).get(id);
    }
}
