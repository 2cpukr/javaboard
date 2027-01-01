package com.javaboard.service.mail;

import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;

/** Sends through the configured SMTP server; keeps one sender for each server while it stays the same. */
@Component
public class SmtpMailTransport implements MailTransport {

    private record Key(MailServer server, String password) {
    }

    /** As many as can be in use at once; a server saved anew takes the place of all. */
    private static final int KEPT = MailProvider.values().length;

    private final Map<Key, JavaMailSenderImpl> senders = new ConcurrentHashMap<>();

    @Override
    public void send(MailServer server, String password, SimpleMailMessage message) {
        sender(server, password).send(message);
    }

    private JavaMailSenderImpl sender(MailServer server, String password) {
        var key = new Key(server, password);
        var kept = senders.get(key);
        if (kept != null) {
            return kept;
        }
        var sender = new JavaMailSenderImpl();
        sender.setHost(server.host());
        sender.setPort(server.port());
        sender.setDefaultEncoding("UTF-8");
        var properties = new Properties();
        if (!server.username().isEmpty()) {
            sender.setUsername(server.username());
            sender.setPassword(password);
            properties.put("mail.smtp.auth", "true");
        }
        properties.put("mail.smtp.starttls.enable", String.valueOf(server.security() == MailSecurity.STARTTLS));
        properties.put("mail.smtp.starttls.required", String.valueOf(server.security() == MailSecurity.STARTTLS));
        properties.put("mail.smtp.ssl.enable", String.valueOf(server.security() == MailSecurity.SSL));
        properties.put("mail.smtp.ssl.checkserveridentity", "true");
        properties.put("mail.smtp.connectiontimeout", "5000");
        properties.put("mail.smtp.timeout", "10000");
        properties.put("mail.smtp.writetimeout", "10000");
        sender.setJavaMailProperties(properties);
        if (senders.size() >= KEPT) {
            senders.clear();
        }
        senders.put(key, sender);
        return sender;
    }
}
