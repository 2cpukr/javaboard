package com.javaboard.service.member;

import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * Whether members' profile text is used at all: site setting {@value #KEY} (group "회원", off by default). While off
 * the member page has no profile box, nothing is shown under posts or offered in the name menu, and saved profiles
 * stay as they are. Templates use {@code @memberBioSwitch}.
 */
@Component("memberBioSwitch")
public class MemberBioSwitch implements SiteSettingDefinitions {

    public static final String KEY = "member.bio_enabled";

    private final CachedSetting<Boolean> enabled;

    public MemberBioSwitch(SiteSettingRepository settings,
                           @Value("${javaboard.member.settings-cache-ttl:60s}") Duration cacheTtl) {
        this.enabled = new CachedSetting<>(settings, KEY, value -> Optional.of(Boolean.parseBoolean(value.trim())),
                false, cacheTtl);
    }

    @Override
    public String settingGroup() {
        return "회원";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.bool(KEY, false,
                "회원 프로필 사용 (마이페이지에서 쓰고, 글 아래와 닉네임 메뉴의 \"프로필 보기\"에 보임)"));
    }

    public boolean enabled() {
        return enabled.get();
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (KEY.equals(event.key())) {
            enabled.evict();
        }
    }
}
