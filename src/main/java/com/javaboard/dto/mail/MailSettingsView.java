package com.javaboard.dto.mail;

import com.javaboard.service.mail.MailSecurity;

import com.javaboard.service.settings.SiteSettingDefinition;

import java.util.List;

/**
 * The 메일 설정 screen: the ways the mails go out ({@code first}, {@code second}: ids; {@code chosen}: the chosen ones a test
 * may be sent through), Resend and Brevo, the saved values of the other server ("" or 0 where the defaults are used), whether the server has the SMTP
 * password, whether mail works, the verification settings with today's sends, and the members' other mails (subjects and texts
 * as saved, placeholders unfilled).
 */
public record MailSettingsView(String first, String second, List<SiteSettingDefinition.Choice> firstChoices,
                               List<SiteSettingDefinition.Choice> secondChoices, List<SiteSettingDefinition.Choice> chosen,
                               List<MailServiceView> services,
                               String host, int port, String username, String security, String from, String siteUrl,
                               boolean hasPassword, boolean configured, List<MailSecurity> securities,
                               boolean verificationEnabled, int hours, String subject, String body,
                               long sentToday, List<MailTemplateView> templates) {
}
