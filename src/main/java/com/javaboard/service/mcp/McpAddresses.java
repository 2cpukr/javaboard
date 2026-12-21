package com.javaboard.service.mcp;

import com.javaboard.service.mail.SiteAddress;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

/**
 * The absolute addresses of the MCP connector: the site address set for mails ({@code mail.site_url}) when there is
 * one, otherwise the address the request came to (behind a proxy, the
 * forwarded one). AI apps compare them exactly (OAuth issuer, protected resource), so they never end with a slash.
 */
@Component
public class McpAddresses {

    public static final String GUEST_PATH = "/mcp/guest";
    public static final String MEMBER_PATH = "/mcp/member";
    public static final String PROTECTED_RESOURCE = "/.well-known/oauth-protected-resource";
    public static final String AUTHORIZATION_SERVER = "/.well-known/oauth-authorization-server";
    public static final String AUTHORIZE = "/oauth/authorize";
    public static final String TOKEN = "/oauth/token";
    public static final String REGISTER = "/oauth/register";

    private final SiteAddress address;

    public McpAddresses(SiteAddress address) {
        this.address = address;
    }

    /** The site's address, without a trailing slash ({@link SiteAddress}). */
    public String site(HttpServletRequest request) {
        return address.of(request);
    }

    /** A path of the site as an absolute address. */
    public String of(HttpServletRequest request, String path) {
        return site(request) + path;
    }
}
