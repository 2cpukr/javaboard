package com.javaboard.controller.mcp;

import com.javaboard.domain.mcp.McpClient;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.AdminAccounts;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.LandingPageSuccessHandler;
import com.javaboard.service.app.AppSignInCodeService;
import com.javaboard.service.mcp.McpAddresses;
import com.javaboard.service.mcp.McpAuthorizationService;
import com.javaboard.service.mcp.McpClientService;
import com.javaboard.service.mcp.McpSettings;
import com.javaboard.service.mcp.McpWritingApps;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.javaboard.controller.site.SitePage;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Where a member allows an AI app to read the site as them ({@value McpAddresses#AUTHORIZE}, OAuth authorization
 * request): a member not signed in signs in first and comes back here; the page names the app and what it may do, and
 * "허용" sends the browser back to the app with a one-time code, "거부" with {@code access_denied}. A request that
 * names an unknown app or an address the app did not register is not sent anywhere: the page says what is wrong.
 * The way back to the app is a page that moves on by itself (a form may only post to this site, CSP form-action).
 */
@SitePage
public class McpAuthorizePageController {

    /** A checked authorization request. */
    record Request(McpClient client, String redirectUri, String challenge, String state) {
    }

    private final McpSettings settings;
    private final McpClientService clients;
    private final McpAuthorizationService authorization;
    private final McpAddresses addresses;
    private final McpWritingApps writingApps;
    private final AdminAccounts adminAccounts;

    public McpAuthorizePageController(McpSettings settings, McpClientService clients,
                                      McpAuthorizationService authorization, McpAddresses addresses,
                                      McpWritingApps writingApps, AdminAccounts adminAccounts) {
        this.settings = settings;
        this.clients = clients;
        this.authorization = authorization;
        this.addresses = addresses;
        this.writingApps = writingApps;
        this.adminAccounts = adminAccounts;
    }

    @GetMapping(McpAddresses.AUTHORIZE)
    public String ask(@RequestParam(name = "client_id", required = false) String clientId,
                      @RequestParam(name = "redirect_uri", required = false) String redirectUri,
                      @RequestParam(name = "response_type", required = false) String responseType,
                      @RequestParam(name = "code_challenge", required = false) String challenge,
                      @RequestParam(name = "code_challenge_method", required = false) String challengeMethod,
                      @RequestParam(name = "state", required = false) String state,
                      @RequestParam(name = "resource", required = false) String resource,
                      @AuthenticationPrincipal DatabaseUserPrincipal principal, HttpServletRequest request,
                      Model model) {
        var checked = check(clientId, redirectUri, responseType, challenge, challengeMethod, state, resource, request);
        if (principal == null) {
            LandingPageSuccessHandler.returnAfterSignIn(request, request.getRequestURI() + "?" + request.getQueryString());
            return "redirect:/login";
        }
        // Member MCP is for ordinary members only. An administrator account (super, registered or appointed — the last
        // signs in on the member side, so its principal carries no admin id) may not connect an AI app.
        if (principal.getAdminUserId() != null || adminAccounts.isAdmin(principal.getUserId())) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "관리자 계정으로는 AI 앱을 연결할 수 없습니다. 회원 계정으로 로그인하세요.");
        }
        model.addAttribute("appName", checked.client().getClientName());
        var appHost = UriComponentsBuilder.fromUriString(checked.redirectUri()).build().getHost();
        model.addAttribute("appHost", appHost);
        model.addAttribute("documentHost", checked.client().getDocumentExpiresAt() == null ? null
                : UriComponentsBuilder.fromUriString(checked.client().getClientId()).build().getHost());
        model.addAttribute("localReturn", checked.redirectUri().startsWith("http://"));
        model.addAttribute("clientId", checked.client().getClientId());
        model.addAttribute("redirectUri", checked.redirectUri());
        model.addAttribute("challenge", checked.challenge());
        model.addAttribute("state", checked.state());
        model.addAttribute("resource", resource);
        model.addAttribute("offersWriting", writingApps.mayWrite(checked.client()));
        return "oauth/authorize";
    }

    @PostMapping(McpAddresses.AUTHORIZE)
    public String answer(@RequestParam(name = "client_id", required = false) String clientId,
                         @RequestParam(name = "redirect_uri", required = false) String redirectUri,
                         @RequestParam(name = "code_challenge", required = false) String challenge,
                         @RequestParam(name = "state", required = false) String state,
                         @RequestParam(name = "resource", required = false) String resource,
                         @RequestParam(name = "decision", required = false) String decision,
                         @RequestParam(name = "write", defaultValue = "false") boolean write,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, HttpServletRequest request,
                         Model model) {
        var checked = check(clientId, redirectUri, "code", challenge, "S256", state, resource, request);
        if (principal == null || principal.getAdminUserId() != null || adminAccounts.isAdmin(principal.getUserId())) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "회원 계정으로 로그인하세요.");
        }
        var back = UriComponentsBuilder.fromUriString(checked.redirectUri());
        if ("allow".equals(decision)) {
            back.queryParam("code", authorization.allow(principal.getUserId(), checked.client(), checked.redirectUri(),
                    checked.challenge(), write && writingApps.mayWrite(checked.client())));
        } else {
            back.queryParam("error", "access_denied");
        }
        if (checked.state() != null) {
            back.queryParam("state", checked.state());
        }
        back.queryParam("iss", addresses.site(request));
        model.addAttribute("appName", checked.client().getClientName());
        model.addAttribute("returnUrl", back.encode().build().toUriString());
        model.addAttribute("allowed", "allow".equals(decision));
        return "oauth/return";
    }

    private Request check(String clientId, String redirectUri, String responseType, String challenge,
                          String challengeMethod, String state, String resource, HttpServletRequest request) {
        if (!settings.memberEnabled()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "이 사이트는 AI 앱 연결(MCP)을 쓰지 않습니다.");
        }
        var client = clients.find(clientId, request.getRemoteAddr()).orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST,
                "등록되지 않은 AI 앱입니다. 앱에서 다시 연결하세요."));
        var uris = client.getRedirectUris();
        var redirect = redirectUri == null && uris.size() == 1 ? uris.getFirst() : redirectUri;
        if (!McpClientService.redirects(client, redirect)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "앱이 등록한 주소가 아닙니다. 앱에서 다시 연결하세요.");
        }
        if (!"code".equals(responseType) || !"S256".equals(challengeMethod)
                || !AppSignInCodeService.validChallenge(challenge)
                || (resource != null && !resource.equals(addresses.of(request, McpAddresses.MEMBER_PATH)))
                || (state != null && state.length() > 500)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "연결 요청이 올바르지 않습니다. 앱에서 다시 연결하세요.");
        }
        var documentHost = client.getDocumentExpiresAt() == null ? null
                : UriComponentsBuilder.fromUriString(client.getClientId()).build().getHost();
        if (!settings.allowsApp(UriComponentsBuilder.fromUriString(redirect).build().getHost(), documentHost)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "이 사이트는 이 AI 앱의 연결을 허용하지 않습니다. 관리자에게 문의하세요.");
        }
        return new Request(client, redirect, challenge, state);
    }
}
