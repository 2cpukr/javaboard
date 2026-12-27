package com.javaboard.service.posting;

import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.message.BlockRules;
import com.javaboard.service.report.ReportRules;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SiteSettingDefinition;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** What a new site starts with; other tests run with {@code javaboard.posting.default-limits=false}. */
class NewMemberSettingsTest {

    private final SettingCache cache = new SettingCache(mock(SiteSettingRepository.class), Duration.ofMinutes(1));

    @Test
    void aNewSiteLimitsNewMembers() {
        var settings = new NewMemberSettings(cache, true);
        var defaults = settings.siteSettings().stream()
                .collect(Collectors.toMap(SiteSettingDefinition::key, SiteSettingDefinition::defaultValue));

        assertThat(defaults).containsEntry("posting.new_member_days", "7")
                .containsEntry("posting.article_new_member_limits", "10분 1\n1일 5")
                .containsEntry("posting.comment_new_member_limits", "10분 1\n1일 5")
                .containsEntry("posting.new_member_message_daily_limit", "5")
                .containsEntry("posting.article_wait", "1시간")
                .containsEntry("posting.comment_wait", "1시간")
                .containsEntry("posting.message_wait", "1시간");
        // Until a value is saved the limits read the same.
        assertThat(PostingKind.values()).allSatisfy(kind ->
                assertThat(settings.waitAfterSignUp(kind)).isEqualTo(Duration.ofHours(1)));
    }

    @Test
    void aNewSiteLetsMembersReportAfterAWeekAndBlockAfterNinetyDays() {
        assertThat(new ReportRules(cache, true).memberDays()).isEqualTo(7);
        assertThat(new BlockRules(cache, true, false).memberDays()).isEqualTo(90);
    }

    @Test
    void withoutTheStartingLimitsNobodyWaits() {
        assertThat(PostingKind.values()).allSatisfy(kind ->
                assertThat(new NewMemberSettings(cache, false).waitAfterSignUp(kind)).isZero());
    }
}
