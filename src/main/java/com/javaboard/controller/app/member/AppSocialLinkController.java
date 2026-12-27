package com.javaboard.controller.app.member;

import com.javaboard.dto.app.AppOwnerConfirmation;
import com.javaboard.dto.member.SocialLinkView;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.app.AppHandoff;
import com.javaboard.security.social.SocialProviders;
import com.javaboard.service.app.AppReauthTickets;
import com.javaboard.service.app.AppSignInCodeService;
import com.javaboard.service.member.MemberSelfService;
import com.javaboard.service.member.MemberSocialService;
import com.javaboard.service.member.SocialAccountQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * The member's SNS links in the app, as on the web's 내 정보: list, link (in the app's browser, with a one-time
 * ticket, ending at the app's address) and unlink (not the last way to sign in). Both need the member to prove again who
 * they are, as on the web: a linked SNS account signs in to this one.
 */
@RestController
@RequestMapping(value = AppSocialLinkController.PATH, produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - My page", description = "회원 앱: 내 정보 수정, 동의, 인증 메일")
public class AppSocialLinkController {

    static final String PATH = "/api/v1/me/social";

    private final SocialAccountQueryService accounts;
    private final MemberSocialService social;
    private final SocialProviders providers;
    private final AppSignInCodeService codes;
    private final MemberSelfService members;
    private final AppReauthTickets reauth;

    public AppSocialLinkController(SocialAccountQueryService accounts, MemberSocialService social,
                                   SocialProviders providers, AppSignInCodeService codes, MemberSelfService members,
                                   AppReauthTickets reauth) {
        this.accounts = accounts;
        this.social = social;
        this.providers = providers;
        this.codes = codes;
        this.members = members;
        this.reauth = reauth;
    }

    @GetMapping
    @Operation(summary = "SNS 연동 상태")
    public List<SocialLinkView> links(@AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return accounts.links(principal.getUserId());
    }

    @PostMapping(value = "/{provider}/link", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "SNS 연동 시작", description = "비밀번호(password)나 본인 재확인 티켓(reauthTicket)으로 확인한 뒤 앱 브라우저로 열 주소(path, 사이트 주소 뒤에 붙임, 3분·한 번)를 줍니다. "
            + "끝나면 브라우저가 app.sign_in_callback?linked=true 또는 ?error=taken|linked|failed로 돌아옵니다")
    public Map<String, String> link(@PathVariable String provider, @RequestBody AppOwnerConfirmation confirmation,
                                    @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        var enabled = providers.enabled().stream().filter(candidate -> candidate.id().equals(provider)).findFirst()
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "사용할 수 없는 SNS입니다."));
        requireOwner(principal.getUserId(), confirmation);
        var ticket = codes.issueLink(principal.getUserId(), enabled.id());
        return Map.of("path", AppHandoff.START + enabled.id() + "/link?ticket=" + URLEncoder.encode(ticket, StandardCharsets.UTF_8));
    }

    @DeleteMapping(value = "/{provider}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "SNS 연동 해제", description = "비밀번호(password)나 본인 재확인 티켓(reauthTicket)으로 확인합니다. 마지막 로그인 방법이면 거부(비밀번호를 먼저 정해야 함)")
    public List<SocialLinkView> unlink(@PathVariable String provider, @RequestBody AppOwnerConfirmation confirmation,
                                       @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        requireOwner(principal.getUserId(), confirmation);
        social.unlink(principal.getUserId(), provider);
        return accounts.links(principal.getUserId());
    }

    private void requireOwner(Long userId, AppOwnerConfirmation confirmation) {
        members.requireConfirmed(userId, confirmation.password(), id -> reauth.take(id, confirmation.reauthTicket()), PATH);
    }
}
