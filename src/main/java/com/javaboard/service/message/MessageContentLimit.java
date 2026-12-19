package com.javaboard.service.message;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.TextLengthLimit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * How long a message's text may be: site setting {@value #KEY}, default {@value #DEFAULT} characters (the old fixed
 * limit). Web and app ({@code MessageForm}); templates use {@code @messageContentLimit}.
 */
@Component("messageContentLimit")
public class MessageContentLimit extends TextLengthLimit {

    public static final String KEY = "message.max_length";
    public static final int DEFAULT = 5_000;

    public MessageContentLimit(SiteSettingRepository settings,
                               @Value("${javaboard.message.settings-cache-ttl:60s}") Duration cacheTtl) {
        super(settings, cacheTtl, KEY, DEFAULT, 100, 50_000, SettingGroups.MESSAGE, "쪽지 최대 글자 수");
    }

    @Override
    public String tooLong(int length) {
        return "내용은 " + formatted(maxLength()) + "자 이하로 입력하세요. 지금 " + formatted(length) + "자입니다.";
    }
}
