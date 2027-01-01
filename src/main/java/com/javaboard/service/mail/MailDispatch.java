package com.javaboard.service.mail;

import com.javaboard.domain.mail.MailFailure;
import com.javaboard.service.settings.GeneralSiteSettings;
import com.javaboard.service.system.AdminAlerts;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.stereotype.Component;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;

/**
 * Hands a mail to the first of the {@link MailRoutes} that takes it. One whose daily limit is reached is asked last
 * rather than not at all: a mail is never held back by a count of ours (사용자 결정 2026-12-23). When another had to
 * stand in, administrators are told ({@link #FAILED_ALERT}), or a wrong key would stay unnoticed.
 */
@Component
class MailDispatch {

    static final String FAILED_ALERT = "MAIL_SERVICE_FAILED";

    /** One server to send through and the sender readers see. */
    record Ready(MailRoute route, String sender) {
    }

    /** The server that took a mail; {@code refusing} and why when one asked before it did not (null: none). */
    record Used(MailRoute route, MailRoute refusing, RuntimeException refused) {
    }

    private final MailRoutes routes;
    private final MailUsage usage;
    private final MailTransport transport;
    private final AdminAlerts alerts;
    private final GeneralSiteSettings site;

    MailDispatch(MailRoutes routes, MailUsage usage, MailTransport transport, AdminAlerts alerts,
                 GeneralSiteSettings site) {
        this.routes = routes;
        this.usage = usage;
        this.transport = transport;
        this.alerts = alerts;
        this.site = site;
    }

    /** Sends and waits; the first server's {@code MailException} when none took it, {@link IllegalStateException} when mail is not set up. */
    void send(String to, String subject, String text) {
        var used = sendThrough(ready(), to, subject, text);
        usage.sent(used.route().provider());
        if (used.refused() != null) {
            tell(used.refusing(), used.route(), MailFailures.of(used.refused()).failure());
        }
    }

    /** The chosen servers in the order they are asked now: all that {@link #sendThrough} needs. Call inside a read-only transaction. */
    List<Ready> ready() {
        return ordered(routes.routes()).stream().map(this::ready).toList();
    }

    private Ready ready(MailRoute route) {
        return new Ready(route, sender(route.server().from()));
    }

    /**
     * Sends through the first of {@code servers} that takes it, without touching the database (nothing is counted);
     * throws like {@link #send(String, String, String)}.
     */
    Used sendThrough(List<Ready> servers, String to, String subject, String text) {
        if (servers.isEmpty()) {
            throw new IllegalStateException("mail is not set up");
        }
        RuntimeException refused = null;
        MailRoute refusing = null;
        for (var server : servers) {
            try {
                send(server, to, subject, text);
            } catch (RuntimeException e) {
                if (refused == null) {
                    refused = e;
                    refusing = server.route();
                } else {
                    refused.addSuppressed(e);
                }
                continue;
            }
            return new Used(server.route(), refusing, refused);
        }
        throw refused;
    }

    /** Sends through this one alone (the test mail); throws like {@link #send(String, String, String)}. */
    void send(MailProvider provider, String to, String subject, String text) {
        var route = routes.routes().stream().filter(chosen -> chosen.provider() == provider).findFirst()
                .orElseThrow(() -> new IllegalStateException(provider.label() + " is not set up"));
        send(ready(route), to, subject, text);
        usage.sent(provider);
    }

    private void send(Ready server, String to, String subject, String text) {
        var message = new SimpleMailMessage();
        message.setFrom(server.sender());
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text);
        transport.send(server.route().server(), server.route().password(), message);
    }

    /** The sender as readers see it: the site's name when only an address was saved (사용자 결정 2027-01-01). */
    private String sender(String from) {
        try {
            var address = new InternetAddress(from);
            if (address.getPersonal() == null) {
                address.setPersonal(site.title(), StandardCharsets.UTF_8.name());
            }
            return address.toString();
        } catch (AddressException | UnsupportedEncodingException e) {
            return from;
        }
    }

    /** Those with mails left today first, otherwise as chosen; nothing is counted when there is no choice. */
    private List<MailRoute> ordered(List<MailRoute> all) {
        return all.size() < 2 ? all : all.stream().sorted(Comparator.comparing(route -> usedUp(route.provider()))).toList();
    }

    private boolean usedUp(MailProvider provider) {
        int limit = routes.dailyLimit(provider);
        return limit > 0 && usage.sentToday(provider) >= limit;
    }

    /** An address the server refuses says nothing of the service. */
    private void tell(MailRoute refusing, MailRoute used, MailFailure failure) {
        if (failure != MailFailure.RECIPIENT) {
            alerts.raise(FAILED_ALERT, refusing.provider().id(), "메일 서비스가 안 됨: " + refusing.provider().label(),
                    "%s에서 메일을 보내지 못해(%s) %s에서 대신 보냈습니다. 메일 설정의 시험으로 확인하세요."
                            .formatted(refusing.provider().label(), failure.label(), used.provider().label()));
        }
    }
}
