package com.javaboard.controller.app.member;

import com.javaboard.dto.app.AppReauthCodeRequest;
import com.javaboard.dto.app.AppReauthTicket;
import com.javaboard.dto.app.AppSocialExchangeRequest;
import com.javaboard.dto.member.ReauthOptions;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.app.AppReauthTickets;
import com.javaboard.service.app.AppSignInCodeService;
import com.javaboard.service.member.reauth.ReauthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Confirming who you are once more in the app (본인 재확인, {@link ReauthService}), for an account without a password
 * before a new email, its first password or withdrawing: an SNS sign-in again in the app's browser (the same start
 * address and code as signing in, traded here instead of for tokens) or a mailed code. Either gives a one-time
 * ticket the next request carries ({@code reauthTicket}).
 */
@RestController
@RequestMapping(value = "/api/v1/me/reauth", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - My page", description = "회원 앱: 내 정보 수정, 동의, 인증 메일")
public class AppReauthController {

    private final ReauthService reauth;
    private final AppSignInCodeService codes;
    private final AppReauthTickets tickets;

    public AppReauthController(ReauthService reauth, AppSignInCodeService codes, AppReauthTickets tickets) {
        this.tickets = tickets;
        this.reauth = reauth;
        this.codes = codes;
    }

    @GetMapping
    @Operation(summary = "본인 재확인 방법", description = "required(비밀번호 없는 계정), providers(다시 로그인할 연동 SNS), "
            + "email(인증된 이메일로 코드 받기 가능). 방법이 하나도 없으면 관리자에게 문의하도록 안내합니다.")
    public ReauthOptions options(@AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return reauth.options(principal.getUserId());
    }

    @PostMapping(value = "/sns", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "SNS로 본인 재확인", description = "providers 중 하나로 SNS 로그인처럼 앱 브라우저에서 startPath에 "
            + "challenge와 again=true(SNS에 이미 로그인돼 있어도 다시 로그인)를 붙여 열고, 돌아온 code와 verifier를 여기로 보냅니다(로그인 토큰 대신 티켓). 이 회원에게 연동된 SNS가 "
            + "아니면 400.")
    public AppReauthTicket sns(@Valid @RequestBody AppSocialExchangeRequest exchange,
                               @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        var userId = codes.redeem(exchange.code(), exchange.verifier()).userId();
        if (!userId.equals(principal.getUserId())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "이 계정에 연동된 SNS로 다시 로그인하세요.");
        }
        return ticket(userId);
    }

    @PostMapping("/email")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "확인 코드 메일 받기", description = "인증된 이메일로 8자 코드(10분)를 보냅니다. 인증된 이메일이 없으면 400, "
            + "1분 안에 다시 요청하면 429")
    public void sendCode(@AuthenticationPrincipal DatabaseUserPrincipal principal) {
        reauth.sendCode(principal.getUserId());
    }

    @PostMapping(value = "/email/confirm", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "확인 코드로 본인 재확인", description = "{\"code\": \"...\"}; 맞으면 티켓, 틀리거나 만료면 400")
    public AppReauthTicket confirmCode(@Valid @RequestBody AppReauthCodeRequest request,
                                       @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        reauth.confirmCode(principal.getUserId(), request.code());
        return ticket(principal.getUserId());
    }

    private AppReauthTicket ticket(Long userId) {
        return new AppReauthTicket(tickets.issue(userId), ReauthService.LIFETIME.toSeconds());
    }
}
