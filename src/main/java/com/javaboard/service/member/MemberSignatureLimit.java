package com.javaboard.service.member;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.TextLengthLimit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * How long a member's signature (shown under each of their posts) may be: site setting {@value #KEY}, default
 * {@value #DEFAULT} characters. The signature form ({@code SignatureForm}); templates use {@code @memberSignatureLimit}.
 */
@Component("memberSignatureLimit")
public class MemberSignatureLimit extends TextLengthLimit {

    public static final String KEY = "member.signature_max_length";
    public static final int DEFAULT = 200;

    public MemberSignatureLimit(SiteSettingRepository settings,
                                @Value("${javaboard.board.settings-cache-ttl:60s}") Duration settingsCacheTtl) {
        super(settings, settingsCacheTtl, KEY, DEFAULT, 10, 2_000, SettingGroups.MEMBER, "서명 최대 글자 수");
    }

    @Override
    public String tooLong(int length) {
        return "서명은 " + formatted(maxLength()) + "자 이하로 입력하세요. 지금 " + formatted(length) + "자입니다.";
    }
}
