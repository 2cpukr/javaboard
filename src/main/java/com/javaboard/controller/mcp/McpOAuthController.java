package com.javaboard.controller.mcp;

import com.javaboard.service.mcp.McpAddresses;
import com.javaboard.service.mcp.McpBlockedApps;
import com.javaboard.service.mcp.McpAuthorizationService;
import com.javaboard.service.mcp.McpClientService;
import com.javaboard.service.mcp.McpOAuthChallenge;
import com.javaboard.service.mcp.McpOAuthException;
import com.javaboard.service.mcp.McpSettings;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The OAuth side of the member MCP endpoint, as AI apps find it on their own (MCP authorization): the protected
 * resource metadata (RFC 9728) and authorization server metadata (RFC 8414) under {@code /.well-known/}, app
 * registration (RFC 7591, public clients) and the token endpoint (authorization code with PKCE, refresh). The member
 * says yes on {@value McpAddresses#AUTHORIZE} ({@link McpAuthorizePageController}). All 404 while administrators keep
 * the member MCP switched off. Errors follow OAuth ({@code error}, {@code error_description}).
 */
@RestController
public class McpOAuthController {

    static final String SCOPE = McpOAuthChallenge.SCOPE;

    private final McpSettings settings;
    private final McpAddresses addresses;
    private final McpClientService clients;
    private final McpAuthorizationService authorization;
    private final McpBlockedApps blockedApps;
    private final JsonMapper json = JsonMapper.builder().build();

    public McpOAuthController(McpSettings settings, McpAddresses addresses, McpClientService clients,
                              McpAuthorizationService authorization, McpBlockedApps blockedApps) {
        this.settings = settings;
        this.addresses = addresses;
        this.clients = clients;
        this.authorization = authorization;
        this.blockedApps = blockedApps;
    }

    @GetMapping(value = {McpAddresses.PROTECTED_RESOURCE, McpAddresses.PROTECTED_RESOURCE + McpAddresses.MEMBER_PATH},
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> protectedResource(HttpServletRequest request) {
        if (!settings.memberEnabled()) {
            return ResponseEntity.notFound().build();
        }
        var metadata = new LinkedHashMap<String, Object>();
        metadata.put("resource", addresses.of(request, McpAddresses.MEMBER_PATH));
        metadata.put("authorization_servers", List.of(addresses.site(request)));
        metadata.put("scopes_supported", scopesSupported());
        metadata.put("bearer_methods_supported", List.of("header"));
        metadata.put("resource_name", "javaboard");
        return cached(metadata);
    }

    @GetMapping(value = {McpAddresses.AUTHORIZATION_SERVER, McpAddresses.AUTHORIZATION_SERVER + McpAddresses.MEMBER_PATH},
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> authorizationServer(HttpServletRequest request) {
        if (!settings.memberEnabled()) {
            return ResponseEntity.notFound().build();
        }
        var metadata = new LinkedHashMap<String, Object>();
        metadata.put("issuer", addresses.site(request));
        metadata.put("authorization_endpoint", addresses.of(request, McpAddresses.AUTHORIZE));
        metadata.put("token_endpoint", addresses.of(request, McpAddresses.TOKEN));
        metadata.put("registration_endpoint", addresses.of(request, McpAddresses.REGISTER));
        metadata.put("scopes_supported", scopesSupported());
        metadata.put("response_types_supported", List.of("code"));
        metadata.put("grant_types_supported", List.of("authorization_code", "refresh_token"));
        metadata.put("code_challenge_methods_supported", List.of("S256"));
        metadata.put("token_endpoint_auth_methods_supported", List.of("none"));
        metadata.put("authorization_response_iss_parameter_supported", true);
        metadata.put("client_id_metadata_document_supported", true);
        return cached(metadata);
    }

    @PostMapping(value = McpAddresses.REGISTER, consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> register(@RequestBody String body, HttpServletRequest request) {
        if (!settings.memberEnabled()) {
            return ResponseEntity.notFound().build();
        }
        JsonNode metadata;
        try {
            metadata = json.readTree(body);
        } catch (JacksonException malformed) {
            throw new McpOAuthException(HttpStatus.BAD_REQUEST, "invalid_client_metadata", "JSON이 올바르지 않습니다.");
        }
        var redirects = new ArrayList<String>();
        var given = metadata.get("redirect_uris");
        if (given != null && given.isArray()) {
            given.forEach(uri -> redirects.add(uri.isString() ? uri.asString() : null));
        }
        var registered = clients.register(text(metadata, "client_name"), redirects,
                text(metadata, "token_endpoint_auth_method"), request.getRemoteAddr());
        var answer = new LinkedHashMap<String, Object>();
        answer.put("client_id", registered.clientId());
        answer.put("client_id_issued_at", registered.issuedAt().getEpochSecond());
        answer.put("client_name", registered.clientName());
        answer.put("redirect_uris", registered.redirectUris());
        answer.put("token_endpoint_auth_method", "none");
        answer.put("grant_types", List.of("authorization_code", "refresh_token"));
        answer.put("response_types", List.of("code"));
        answer.put("scope", SCOPE);
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(answer);
    }

    @PostMapping(value = McpAddresses.TOKEN, consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> token(@RequestParam MultiValueMap<String, String> form,
                                                     HttpServletRequest request) {
        if (!settings.memberEnabled()) {
            return ResponseEntity.notFound().build();
        }
        var client = clients.find(form.getFirst("client_id"), request.getRemoteAddr())
                .orElseThrow(() -> new McpOAuthException(HttpStatus.UNAUTHORIZED, "invalid_client", "등록되지 않은 앱입니다."));
        if (blockedApps.blocks(client)) {
            throw new McpOAuthException(HttpStatus.BAD_REQUEST, "unauthorized_client", "이 사이트는 이 AI 앱의 연결을 막았습니다.");
        }
        var resource = form.getFirst("resource");
        if (resource != null && !resource.equals(addresses.of(request, McpAddresses.MEMBER_PATH))) {
            throw new McpOAuthException(HttpStatus.BAD_REQUEST, "invalid_target", "resource가 이 사이트의 MCP 주소가 아닙니다.");
        }
        var userAgent = request.getHeader(HttpHeaders.USER_AGENT);
        var granted = switch (form.getFirst("grant_type") == null ? "" : form.getFirst("grant_type")) {
            case "authorization_code" -> authorization.exchange(client, form.getFirst("code"),
                    form.getFirst("code_verifier"), form.getFirst("redirect_uri"), request.getRemoteAddr(), userAgent);
            case "refresh_token" -> authorization.refresh(client, form.getFirst("refresh_token"), request.getRemoteAddr(),
                    userAgent);
            default -> throw new McpOAuthException(HttpStatus.BAD_REQUEST, "unsupported_grant_type",
                    "grant_type은 authorization_code나 refresh_token이어야 합니다.");
        };
        var tokens = granted.tokens();
        var answer = new LinkedHashMap<String, Object>();
        answer.put("access_token", tokens.accessToken());
        answer.put("token_type", "Bearer");
        answer.put("expires_in", Math.max(1, Duration.between(Instant.now(), tokens.accessTokenExpiresAt()).toSeconds()));
        answer.put("refresh_token", tokens.refreshToken());
        answer.put("scope", McpOAuthChallenge.scopes(granted.write() && settings.memberWriteEnabled()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header(HttpHeaders.PRAGMA, "no-cache").body(answer);
    }

    @ExceptionHandler(McpOAuthException.class)
    public ResponseEntity<Map<String, Object>> oauthError(McpOAuthException error) {
        return ResponseEntity.status(error.status()).cacheControl(CacheControl.noStore())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("error", error.code(), "error_description", error.getMessage()));
    }

    /** What an app may ask for: writing only while administrators have it on. */
    private List<String> scopesSupported() {
        return settings.memberWriteEnabled() ? List.of(SCOPE, McpOAuthChallenge.WRITE_SCOPE) : List.of(SCOPE);
    }

    private static ResponseEntity<Map<String, Object>> cached(Map<String, Object> metadata) {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePublic()).body(metadata);
    }

    private static String text(JsonNode node, String name) {
        var value = node == null ? null : node.get(name);
        return value != null && value.isString() ? value.asString() : null;
    }
}
