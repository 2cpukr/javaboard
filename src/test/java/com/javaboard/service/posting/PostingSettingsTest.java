package com.javaboard.service.posting;

import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SiteSettingDefinition;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** What a new site starts with; other tests run with {@code javaboard.posting.default-limits=false}. */
class PostingSettingsTest {

    private final SettingCache cache = new SettingCache(mock(SiteSettingRepository.class), Duration.ofMinutes(1));

    @Test
    void aNewSiteLimitsNewMembers() {
        var settings = new PostingSettings(cache, true);
        var defaults = settings.siteSettings().stream()
                .collect(Collectors.toMap(SiteSettingDefinition::key, SiteSettingDefinition::defaultValue));

        assertThat(defaults).containsEntry("posting.comment_new_member_limits", "1분 1\n1일 5")
                .containsEntry("posting.article_wait", "1시간")
                .containsEntry("posting.comment_wait", "0")
                .containsEntry("posting.message_wait", "0");
        // Until a value is saved the limits read the same.
        assertThat(settings.waitAfterSignUp(PostingKind.ARTICLE)).isEqualTo(Duration.ofHours(1));
        assertThat(settings.waitAfterSignUp(PostingKind.COMMENT)).isZero();
    }

    @Test
    void withoutTheStartingLimitsNobodyWaits() {
        assertThat(new PostingSettings(cache, false).waitAfterSignUp(PostingKind.ARTICLE)).isZero();
    }
}
