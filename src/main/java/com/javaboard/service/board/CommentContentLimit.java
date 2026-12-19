package com.javaboard.service.board;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.TextLengthLimit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * How long a comment may be: site setting {@value #KEY}, default {@value #DEFAULT} characters (the old fixed limit).
 * Web and app comment forms ({@code CommentForm}); templates use {@code @commentContentLimit}.
 */
@Component("commentContentLimit")
public class CommentContentLimit extends TextLengthLimit {

    public static final String KEY = "comment.max_length";
    public static final int DEFAULT = 2_000;

    public CommentContentLimit(SiteSettingRepository settings,
                               @Value("${javaboard.board.settings-cache-ttl:60s}") Duration settingsCacheTtl) {
        super(settings, settingsCacheTtl, KEY, DEFAULT, 100, 20_000, SettingGroups.BOARD, "댓글 최대 글자 수");
    }

    @Override
    public String tooLong(int length) {
        return "댓글은 " + formatted(maxLength()) + "자 이하로 입력하세요. 지금 " + formatted(length) + "자입니다.";
    }
}
