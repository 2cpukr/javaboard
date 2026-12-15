package com.javaboard.controller.admin.policy;

import com.javaboard.security.menu.AdminMenu;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.policy.PolicyDocumentView;
import com.javaboard.dto.policy.PolicyEnabledRequest;
import com.javaboard.dto.policy.PolicyUpdateRequest;
import com.javaboard.service.policy.PolicyDocumentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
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

    public PolicyAdminController(PolicyDocumentService policies) {
        this.policies = policies;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "약관·방침 전체 조회")
    @ApiResponse(responseCode = "200", description = "조회 성공", useReturnTypeSchema = true)
    public List<PolicyDocumentView> findAll() {
        return policies.all();
    }

    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "약관·방침 본문 수정",
            description = "문서(terms, privacy, collection, marketing, third_party)의 본문을 바꿉니다. 일반 텍스트이며 최대 30,000자입니다. 쓰기 요청에는 CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "200", description = "수정 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "본문이 없거나 너무 김",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "없는 문서",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    public PolicyDocumentView update(@PathVariable String id, @Valid @RequestBody PolicyUpdateRequest request) {
        return policies.update(id, request.content());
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
}
