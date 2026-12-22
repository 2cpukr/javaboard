package com.javaboard.security.admin;

import org.springframework.stereotype.Component;

import java.util.Optional;
import org.thymeleaf.context.IExpressionContext;
import org.thymeleaf.context.IWebContext;
import org.thymeleaf.linkbuilder.StandardLinkBuilder;
import org.thymeleaf.spring6.SpringTemplateEngine;

/**
 * Template links ({@code @{/admin/...}}) at the module door the page was reached by ({@link AdminEntrances}) and with
 * the secret admin path ({@link AdminAccess#prefix()}), on admin and site
 * pages alike. Done here rather than in {@code encodeURL}, which Spring Security turns off and the content-hash
 * address resolver answers without passing on.
 */
@Component
public class AdminLinkBuilder extends StandardLinkBuilder {

    private final AdminAccess access;
    private final AdminEntrances entrances;

    public AdminLinkBuilder(AdminAccess access, AdminEntrances entrances, SpringTemplateEngine engine) {
        this.access = access;
        this.entrances = entrances;
        if (!access.prefix().isEmpty() || entrances.any()) {
            engine.setLinkBuilder(this);
        }
    }

    @Override
    protected String processLink(IExpressionContext context, String link) {
        var processed = super.processLink(context, link);
        if (!(context instanceof IWebContext web)) {
            return processed;
        }
        var request = web.getExchange().getRequest();
        var path = request.getApplicationPath();
        var door = web.getExchange().getAttributeValue(AdminEntrances.ATTRIBUTE) instanceof AdminEntrance entrance
                ? Optional.of(entrance) : Optional.<AdminEntrance>empty();
        return entrances.address(access, processed, path, request.getServerName(), door);
    }
}
