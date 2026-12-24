package com.javaboard.service.member;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Whether members' profile text and signature are used at all: site settings {@value #KEY} and {@value #SIGNATURE_KEY}
 * (group "회원", both off by default). The profile is shown only from the name menu's "프로필 보기"; the signature under
 * the member's posts. While one is off the member page has no box for it, nothing of it is shown, and what members saved
 * stays as it is. Templates use {@code @memberBioSwitch}.
 */
@Component("memberBioSwitch")
public class MemberBioSwitch implements SiteSettingDefinitions {

    public static final String KEY = "member.bio_enabled";
    public static final String SIGNATURE_KEY = "member.signature_enabled";
    private static final SiteSettingDefinition SETTING = SiteSettingDefinition.bool(KEY, false,
            "회원 자기소개 사용 (마이페이지에서 쓰고, 닉네임을 누르면 나오는 \"프로필 보기\"에 보임)");
    private static final SiteSettingDefinition SIGNATURE = SiteSettingDefinition.bool(SIGNATURE_KEY, false,
            "회원 서명 사용 (마이페이지에서 쓰고, 그 회원의 글 아래에 보임)");

    private final CachedSetting<Boolean> enabled;
    private final CachedSetting<Boolean> signatures;

    public MemberBioSwitch(SettingCache settings) {
        this.enabled = settings.flag(SETTING);
        this.signatures = settings.flag(SIGNATURE);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.MEMBER;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SETTING,
                SIGNATURE);
    }

    public boolean enabled() {
        return enabled.get();
    }

    /** Whether members' signatures are used. */
    public boolean signaturesEnabled() {
        return signatures.get();
    }
}
