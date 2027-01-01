package com.javaboard.controller.admin.member;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.member.AdminMemberAccountView;
import com.javaboard.dto.member.AdminSocialMailRequest;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.member.MemberAccountAdminService;
import com.javaboard.service.member.MemberEmailCheck;
import com.javaboard.service.member.connect.SocialConnectMails;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** "연결 메일" of the member edit dialog: a link for a member who lost their SNS account to connect their new one. */
@AdminMenu("members")
@RestController
@RequestMapping("/api/admin/members/{id}")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Members", description = "회원 관리 API")
public class MemberSocialMailApiController {

    private final SocialConnectMails mails;
    private final MemberEmailCheck emailCheck;
    private final MemberAccountAdminService accounts;

    public MemberSocialMailApiController(SocialConnectMails mails, MemberEmailCheck emailCheck, MemberAccountAdminService accounts) {
        this.accounts = accounts;
        this.mails = mails;
        this.emailCheck = emailCheck;
    }

    @PostMapping(value = "/social/{provider}/mail", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "새 SNS 연결 메일 보내기",
            description = "그 주소로 24시간 동안 한 번 쓸 수 있는 링크를 보냅니다. 앞서 보낸 링크는 못 쓰게 됩니다. 링크로 그 SNS의 새 계정을 "
                    + "연결하면 전에 연동한 그 SNS 계정은 없어지고 이메일이 그 주소로 바뀝니다. MEMBER_SOCIAL_MAIL_SEND로 감사 기록됩니다. CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "200", description = "보냄", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "잘못된 주소, 차단한 회원, 메일이나 그 SNS 로그인이 꺼져 있음",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "다른 계정이 쓰는 이메일 또는 탈퇴한 회원",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "오늘 보낼 수 있는 만큼 보냄",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public AdminMemberAccountView send(@PathVariable Long id, @PathVariable String provider,
                                       @Valid @RequestBody AdminSocialMailRequest request) {
        emailCheck.requireTakesMail(request.email());
        mails.send(id, provider, request.email());
        return accounts.view(id);
    }

    @DeleteMapping(value = "/social-mail", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "새 SNS 연결 메일 취소",
            description = "보낸 링크를 못 쓰게 합니다. MEMBER_SOCIAL_MAIL_CANCEL로 감사 기록됩니다. CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "200", description = "취소함", useReturnTypeSchema = true)
    public AdminMemberAccountView cancel(@PathVariable Long id) {
        mails.cancel(id);
        return accounts.view(id);
    }
}
