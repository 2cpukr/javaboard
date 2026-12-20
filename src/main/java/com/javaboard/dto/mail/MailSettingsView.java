package com.javaboard.dto.mail;

import com.javaboard.service.mail.MailSecurity;
import com.javaboard.service.mail.MailSettings;

import java.util.List;

/**
 * The 메일 설정 screen: the saved server values ("" or 0 where the environment's are used) next to the environment's,
 * whether mail works, the verification settings with today's sends, and the subjects of the other members' mails
 * (as saved, {@code {사이트이름}} unfilled).
 */
public record MailSettingsView(String host, int port, String username, String security, String from, String siteUrl,
                               MailSettings.Environment environment, boolean configured, List<MailSecurity> securities,
                               boolean verificationEnabled, int hours, int dailyLimit, String subject, String body,
                               long sentToday, String reauthSubject, String findUsernameSubject,
                               String passwordResetSubject) {
}
