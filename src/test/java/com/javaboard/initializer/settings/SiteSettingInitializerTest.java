package com.javaboard.initializer.settings;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.point.PointSettings;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.service.settings.GeneralSiteSettings;
import com.javaboard.service.settings.ServiceTimeZone;
import com.javaboard.service.settings.SiteLanguage;
import com.javaboard.service.settings.SiteSettingPlacement;
import com.javaboard.service.settings.SiteSettingRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
// The initializer seeds what the setting owners define, so they come along.
@Import({SiteSettingInitializer.class, SiteSettingRegistry.class, SettingCache.class, GeneralSiteSettings.class, AdminListSettings.class,
        ServiceTimeZone.class, SiteLanguage.class, SiteSettingPlacement.class, PointSettings.class,
        com.javaboard.service.analytics.SiteAnalytics.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class SiteSettingInitializerTest {

    @Autowired
    private SiteSettingInitializer initializer;

    @Autowired
    private SiteSettingRepository repository;

    @BeforeEach
    void clearSettings() {
        repository.deleteAll();
    }

    @Test
    void repeatedRunsInsertEachDefaultOnlyOnce() {
        runInitializer();
        assertThat(repository.count()).isEqualTo(14);

        runInitializer();

        assertThat(repository.findAll())
                .extracting(setting -> setting.getSettingKey())
                .containsExactlyInAnyOrder("site.title", "site.description", "point.enabled", "analytics.script", "analytics.public_titles", "analytics.member_titles",
                        "admin.page_size", "site.time_zone", "site.language", "point.login", "point.message_send",
                        "point.message_daily_limit", "point.expire_days", "point.comment_article_days");
        assertThat(setting("site.title").getSettingValue()).isEqualTo("Javaboard");
        assertThat(setting("site.description").getSettingValue()).isNotBlank();
        assertThat(setting("point.enabled").getSettingValue()).isEqualTo("false");
        assertThat(setting("point.enabled").getValueType()).isEqualTo("BOOLEAN");
        assertThat(setting("point.expire_days").getSettingValue()).isEqualTo("0");
        assertThat(setting("point.comment_article_days").getSettingValue()).isEqualTo("90");
        assertThat(setting("analytics.script").getSettingValue()).isEmpty();
        assertThat(setting("admin.page_size").getSettingValue()).isEqualTo("20");
        assertThat(setting("admin.page_size").getValueType()).isEqualTo("NUMBER");
        assertThat(setting("site.time_zone").getSettingValue()).isEqualTo("Asia/Seoul");
        assertThat(setting("site.language").getSettingValue()).isEqualTo("ko");
        assertThat(repository.existsById("site.logo_url")).isFalse();
    }

    @Test
    void fillsMissingDefaultsWithoutChangingExistingSettings() {
        repository.save(new SiteSetting("site.title", "운영 사이트", "STRING", "운영자 설정"));
        repository.save(new SiteSetting("site.logo_url", "/images/custom-logo.png", "STRING", null));
        SiteSetting originalTitle = setting("site.title");

        runInitializer();
        runInitializer();

        assertThat(repository.findAll())
                .extracting(setting -> setting.getSettingKey())
                .containsExactlyInAnyOrder("site.title", "site.description", "point.enabled", "analytics.script", "analytics.public_titles", "analytics.member_titles",
                        "admin.page_size", "site.time_zone", "site.language", "point.login", "point.message_send",
                        "point.message_daily_limit", "point.expire_days", "point.comment_article_days", "site.logo_url");
        assertThat(originalTitle.getUpdatedAt()).isNotNull();
        assertThat(setting("site.title")).usingRecursiveComparison().isEqualTo(originalTitle);
        assertThat(setting("site.logo_url").getSettingValue()).isEqualTo("/images/custom-logo.png");
    }

    private void runInitializer() {
        initializer.run(new DefaultApplicationArguments());
    }

    private SiteSetting setting(String key) {
        return repository.findById(key).orElseThrow();
    }
}
