package com.javaboard.support;

import com.javaboard.service.mail.MailServer;
import com.javaboard.service.mail.MailTransport;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Keeps the mails the site sends instead of handing them to an SMTP server ({@link WithRecordedMail}). */
@TestConfiguration
public class RecordingMail {

    public static final List<SimpleMailMessage> SENT = new CopyOnWriteArrayList<>();
    /** The servers they went through, in the same order. */
    public static final List<MailServer> SERVERS = new CopyOnWriteArrayList<>();
    /** A host name that makes sending fail, as an unreachable server would. */
    public static final String FAILING_HOST = "unreachable.example.test";

    public static void clear() {
        SENT.clear();
        SERVERS.clear();
    }

    @Bean
    @Primary
    MailTransport recordingMailTransport() {
        return (server, password, message) -> {
            if (FAILING_HOST.equals(server.host())) {
                throw new MailSendException("Couldn't connect to host " + server.host());
            }
            SERVERS.add(server);
            SENT.add(message);
        };
    }

    /** The first recorded mail sent to {@code address} (other mails of the same request go elsewhere). */
    public static SimpleMailMessage to(String address) {
        return SENT.stream().filter(mail -> mail.getTo() != null && List.of(mail.getTo()).contains(address)).findFirst()
                .orElseThrow(() -> new AssertionError("no mail to " + address));
    }

    /** The path and query of the first https link in a mail, to open on the test server. */
    public static String path(SimpleMailMessage mail) {
        var uri = java.net.URI.create(link(mail));
        return uri.getPath() + "?" + uri.getRawQuery();
    }

    /** The first https link in a mail. */
    public static String link(SimpleMailMessage mail) {
        return mail.getText().lines().map(String::strip).filter(line -> line.startsWith("https://")).findFirst().orElseThrow();
    }
}
