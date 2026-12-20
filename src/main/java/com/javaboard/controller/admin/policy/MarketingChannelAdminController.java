package com.javaboard.controller.admin.policy;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.member.MarketingChannelView;
import com.javaboard.dto.policy.MarketingChannelsRequest;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.member.MarketingChannelAdmin;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@AdminMenu("policies")
@RestController
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Policies", description = "이용약관·개인정보처리방침·동의서 관리 API")
public class MarketingChannelAdminController {

    private final MarketingChannelAdmin channels;

    public MarketingChannelAdminController(MarketingChannelAdmin channels) {
        this.channels = channels;
    }

    @PutMapping(value = "/api/admin/policies/marketing/channels", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "마케팅 정보를 받을 방법 고르기",
            description = "회원 가입·마이페이지·앱에서 회원이 고를 수 있는 받을 방법(email, sms, notification, message)을 정합니다. "
                    + "하나 이상이어야 합니다. 회원이 이미 고른 방법은 그대로 둡니다. SITE_SETTING_UPDATE로 감사 기록됩니다. CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "200", description = "변경 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "없거나 모르는 방법",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    public List<MarketingChannelView> save(@Valid @RequestBody MarketingChannelsRequest request) {
        return channels.save(request.channels());
    }
}
