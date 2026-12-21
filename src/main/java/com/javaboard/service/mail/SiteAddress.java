package com.javaboard.service.mail;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.Optional;

/**
 * The site's own address, without a trailing slash: the one set as the site address ({@code mail.site_url}) when
 * there is one, otherwise the address the request came to (behind a proxy, the forwarded one). With one set, the
 * site names itself the same however it was reached ({@code www.} or not, another domain, an IP address): links in
 * mails, the MCP connector's addresses, and a post's canonical and link preview addresses (design review 21, R02).
 */
@Component
public class SiteAddress {

    private final MailSettings mail;

    public SiteAddress(MailSettings mail) {
        this.mail = mail;
    }

    /** The site's address for this request. */
    public String of(HttpServletRequest request) {
        return trimmed(configured().orElseGet(() -> ServletUriComponentsBuilder.fromContextPath(request).build().toUriString()));
    }

    /** The site's address for the request being handled now. */
    public String current() {
        return trimmed(configured().orElseGet(() -> ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString()));
    }

    private Optional<String> configured() {
        var configured = mail.siteUrl();
        return configured == null || configured.isBlank() ? Optional.empty() : Optional.of(configured);
    }

    private static String trimmed(String base) {
        return base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }
}
