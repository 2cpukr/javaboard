package com.javaboard.controller.site;

import com.javaboard.service.visitor.PreviewRequest;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Whether the page being drawn was asked for by a phone (templates: {@code @phoneRequest.phone()}), so a site can
 * leave a part out of a phone's page and load it only when the visitor opens it (the folded footer,
 * {@link SiteFooterController}). Phones say so in {@code Sec-CH-UA-Mobile: ?1} or with "Mobi" in their User-Agent;
 * an administrator's preview says which of the two it shows ({@link PreviewRequest});
 * anything else, also a request without those headers, is treated as a wide screen and gets the whole page. Nothing
 * is stored or logged.
 */
@Component("phoneRequest")
public class PhoneRequest {

    public boolean phone() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return false;
        }
        return phone(attributes.getRequest());
    }

    static boolean phone(HttpServletRequest request) {
        if (PreviewRequest.is(request)) {
            return PreviewRequest.phone(request);
        }
        var hint = request.getHeader("Sec-CH-UA-Mobile");
        if (hint != null) {
            return "?1".equals(hint.strip());
        }
        var agent = request.getHeader("User-Agent");
        return agent != null && agent.contains("Mobi");
    }
}
