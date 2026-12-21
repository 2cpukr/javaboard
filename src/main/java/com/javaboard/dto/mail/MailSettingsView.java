package com.javaboard.dto.mail;

import com.javaboard.service.mail.MailSecurity;

import java.util.List;

/**
 * The 메일 설정 screen: the saved server values ("" or 0 where the defaults are used), whether the server has the SMTP
 * password, whether mail works, the verification settings with today's sends, and the members' other mails (subjects and texts
 * as saved, placeholders unfilled).
 */
public record MailSettingsView(String host, int port, String username, String security, String from, String siteUrl,
                               boolean hasPassword, boolean configured, List<MailSecurity> securities,
                               boolean verificationEnabled, int hours, int dailyLimit, String subject, String body,
                               long sentToday, List<MailTemplateView> templates) {
}
