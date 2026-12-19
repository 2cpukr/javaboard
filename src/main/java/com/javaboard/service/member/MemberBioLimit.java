package com.javaboard.service.member;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.TextLengthLimit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * How long a member's profile text may be: site setting {@value #KEY}, default {@value #DEFAULT} characters. The
 * profile form ({@code BioForm}); templates use {@code @memberBioLimit}.
 */
@Component("memberBioLimit")
public class MemberBioLimit extends TextLengthLimit {

    public static final String KEY = "member.bio_max_length";
    public static final int DEFAULT = 200;

    public MemberBioLimit(SiteSettingRepository settings,
                          @Value("${javaboard.board.settings-cache-ttl:60s}") Duration settingsCacheTtl) {
        super(settings, settingsCacheTtl, KEY, DEFAULT, 10, 5_000, SettingGroups.MEMBER, "자기소개 최대 글자 수");
    }

    @Override
    public String tooLong(int length) {
        return "자기소개는 " + formatted(maxLength()) + "자 이하로 입력하세요. 지금 " + formatted(length) + "자입니다.";
    }
}
