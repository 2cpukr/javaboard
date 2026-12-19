package com.javaboard.service.marketing;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * The common text under every marketing mailing (setting {@value #KEY}, plain text an administrator changes on the
 * mailing screen, {@link MarketingAdminService#saveFooter}): added after the body of a message and shown under the body on the mailing's page, above its
 * unsubscribe button.
 */
@Component
public class MarketingFooter implements SiteSettingDefinitions {

    public static final String KEY = "marketing.footer";
    public static final int MAX_LENGTH = 1000;
    public static final String DEFAULT = """
            본 메시지는 마케팅 정보 수신에 동의하신 회원님께 보내 드리는 안내입니다.
            더 이상 받기를 원하지 않으시면 수신거부를 눌러 주세요. 받는 방법은 마이페이지에서 언제든 바꿀 수 있습니다.""";

    private final SiteSettingRepository settings;

    public MarketingFooter(SiteSettingRepository settings) {
        this.settings = settings;
    }

    @Override
    public String settingGroup() {
        return SettingGroups.POLICY;
    }

    @Override
    public String settingsPage() {
        return "/admin/marketing";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.text(KEY, DEFAULT, "마케팅 이벤트 발송 아래에 붙는 공통 문구(텍스트)"));
    }

    @Transactional(readOnly = true)
    public String text() {
        return settings.findById(KEY).map(SiteSetting::getSettingValue).orElse(DEFAULT).strip();
    }

    /** The text of a message: the body, then the footer. */
    public static String join(String body, String footer) {
        return footer.isBlank() ? body : body.strip() + "\n\n" + footer;
    }
}
