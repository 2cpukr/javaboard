package com.javaboard.service.member;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.TextLengthLimit;
import org.springframework.stereotype.Component;


/**
 * How long a member's signature (shown under each of their posts) may be: site setting {@value #KEY}, default
 * {@value #DEFAULT} characters. The signature form ({@code SignatureForm}); templates use {@code @memberSignatureLimit}.
 */
@Component("memberSignatureLimit")
public class MemberSignatureLimit extends TextLengthLimit {

    public static final String KEY = "member.signature_max_length";
    public static final int DEFAULT = 200;

    public MemberSignatureLimit(SettingCache settings) {
        super(settings, KEY, DEFAULT, 10, 2_000, SettingGroups.MEMBER, "서명 최대 글자 수");
    }

    @Override
    public String tooLong(int length) {
        return "서명은 " + formatted(maxLength()) + "자 이하로 입력하세요. 지금 " + formatted(length) + "자입니다.";
    }
}
