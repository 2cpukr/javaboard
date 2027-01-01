package com.javaboard.service.mail.bounce;

import com.javaboard.exception.BusinessException;
import com.javaboard.service.mail.MailKeys;
import com.javaboard.service.mail.MailProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Takes what the mail services report ({@code /webhooks/mail/<service>}) and tells of each mail that came back
 * ({@link MailBouncedEvent}): the member's verification and the mail request records listen. Nothing of a report is
 * kept or logged. Only a report proven to be the service's own is read.
 */
@Service
public class MailBounces {

    /** Where the services report to, before the service's id. */
    public static final String PATH = "/webhooks/mail/";

    private final List<MailWebhook> webhooks;
    private final MailKeys keys;
    private final ApplicationEventPublisher events;
    private final JsonMapper json = JsonMapper.builder().build();

    MailBounces(List<MailWebhook> webhooks, MailKeys keys, ApplicationEventPublisher events) {
        this.webhooks = webhooks;
        this.keys = keys;
        this.events = events;
    }

    /** 404 for an unknown service or one without its secret, 401 when the report is not proven, 400 when it is not JSON. */
    @Transactional
    public void report(String service, Function<String, String> header, byte[] body) {
        var webhook = webhooks.stream().filter(each -> each.provider().id().equals(service) && keys.hearsBounces(each.provider()))
                .findFirst().orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "받지 않는 주소입니다."));
        if (!webhook.genuine(header, body, keys.webhookSecret(webhook.provider()))) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "보낸 곳을 확인할 수 없습니다.");
        }
        webhook.bounced(read(body)).forEach(bounced -> events.publishEvent(
                new MailBouncedEvent(bounced.email().strip().toLowerCase(Locale.ROOT), bounced.bounce())));
    }

    private JsonNode read(byte[] body) {
        try {
            return json.readTree(body);
        } catch (JacksonException e) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "읽을 수 없는 내용입니다.");
        }
    }
}
