package com.javaboard.dto.mail;

import java.util.List;

/**
 * One of the members' other mails on 메일 설정: its id (the API path), name, subject and text as saved, the placeholders
 * it may use and the one it must keep.
 */
public record MailTemplateView(String id, String label, String subject, String body, List<String> placeholders,
                               String required) {
}
