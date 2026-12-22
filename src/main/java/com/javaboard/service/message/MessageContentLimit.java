package com.javaboard.service.message;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.TextLengthLimit;
import org.springframework.stereotype.Component;


/**
 * How long a message's text may be: site setting {@value #KEY}, default {@value #DEFAULT} characters (user
 * decision 2026-12-22). Web and app ({@code MessageForm}); templates use {@code @messageContentLimit}.
 */
@Component("messageContentLimit")
public class MessageContentLimit extends TextLengthLimit {

    public static final String KEY = "message.max_length";
    public static final int DEFAULT = 1_000;

    public MessageContentLimit(SettingCache settings) {
        super(settings, KEY, DEFAULT, 100, 50_000, SettingGroups.MESSAGE, "쪽지 최대 글자 수");
    }

    @Override
    public String tooLong(int length) {
        return "내용은 " + formatted(maxLength()) + "자 이하로 입력하세요. 지금 " + formatted(length) + "자입니다.";
    }
}
