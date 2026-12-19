package com.javaboard.service.member;

import com.javaboard.exception.BusinessException;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.TextLengthLimit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * How long a nickname may be: {@value #MIN} characters up to site setting {@value #KEY} (default {@value #DEFAULT},
 * at most {@value #MAX}, the column's size). Every way a nickname is chosen checks it through
 * {@link MemberAccountRules} (sign-up, SNS sign-up, 내 정보 and the app, administrators); a nickname that was longer
 * before the limit went down stays until it is changed. Templates use {@code @nicknameLengthLimit}; the app gets it in
 * its start information.
 */
@Component("nicknameLengthLimit")
public class NicknameLengthLimit extends TextLengthLimit {

    public static final String KEY = "member.nickname_max_length";
    public static final int DEFAULT = 30;
    public static final int MIN = 2;
    public static final int MAX = 80;

    public NicknameLengthLimit(SiteSettingRepository settings,
                               @Value("${javaboard.board.settings-cache-ttl:60s}") Duration settingsCacheTtl) {
        super(settings, settingsCacheTtl, KEY, DEFAULT, MIN, MAX, SettingGroups.MEMBER, "닉네임 최대 글자 수");
    }

    @Override
    public String tooLong(int length) {
        return "닉네임은 " + MIN + "~" + maxLength() + "자여야 합니다.";
    }

    /** "2~30자", the hint under nickname boxes. */
    public String hint() {
        return MIN + "~" + maxLength() + "자";
    }

    /** Refuses (400 on {@code nickname}) a nickname longer than the limit. */
    public void requireFits(String nickname) {
        if (!fits(nickname)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "nickname", tooLong(count(nickname)));
        }
    }
}
