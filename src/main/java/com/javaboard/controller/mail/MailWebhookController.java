package com.javaboard.controller.mail;

import com.javaboard.service.mail.bounce.MailBounces;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Where Resend and Brevo report the mails that came back; each report proves itself ({@link MailBounces}). */
@Hidden
@RestController
public class MailWebhookController {

    private static final byte[] NOTHING = {};

    private final MailBounces bounces;

    public MailWebhookController(MailBounces bounces) {
        this.bounces = bounces;
    }

    @PostMapping(MailBounces.PATH + "{service}")
    @ResponseStatus(HttpStatus.OK)
    public void report(@PathVariable String service, @RequestBody(required = false) byte[] body, HttpServletRequest request) {
        bounces.report(service, request::getHeader, body == null ? NOTHING : body);
    }
}
