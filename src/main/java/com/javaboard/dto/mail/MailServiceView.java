package com.javaboard.dto.mail;

/**
 * Resend or Brevo on 메일 설정: whether the server has its key and the secret its bounce reports are checked with (the
 * values are never shown), its daily limit (0: none), the mails of today and the address to give it for the reports
 * ("" until the site's address is saved).
 */
public record MailServiceView(String id, String label, boolean chosen, boolean hasKey, int dailyLimit, long sentToday,
                              boolean hasWebhookSecret, String webhookUrl) {
}
