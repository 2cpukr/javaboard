package com.javaboard.service.footer;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.repository.settings.SiteSettingRepository;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The administrator's footer links, text and notice board. */
class FooterExtrasTest {

    private final SiteSettingRepository settings = mock(SiteSettingRepository.class);
    private final FooterExtras extras = new FooterExtras(new SettingCache(settings, Duration.ZERO));

    private void set(String key, String value) {
        when(settings.findById(key)).thenReturn(Optional.of(new SiteSetting(key, value, "STRING", "")));
    }

    @Test
    void linksAndTextFollowTheLines() {
        set(FooterExtras.LINKS, "책임한계와 법적고지 | /boards/notice/1\n이메일주소무단수집거부 | https://example.com/x");
        set(FooterExtras.TEXT, "회사 123\n\n무단 전재 금지");
        assertThat(extras.footerLinks()).extracting(FooterLink::title, FooterLink::href).containsExactly(
                tuple("책임한계와 법적고지", "/boards/notice/1"), tuple("이메일주소무단수집거부", "https://example.com/x"));
        assertThat(extras.text()).containsExactly("회사 123", "무단 전재 금지");
    }

    @Test
    void boldNamesAndEmptyLinesBetweenRows() {
        var saved = extras.siteSettings().getFirst().normalizer()
                .apply("\n이용약관 | /policies/terms\n**개인정보처리방침** | /policies/privacy\n\n\n 법적고지 | /boards/notice/2 \n\n");
        assertThat(saved).contains("이용약관 | /policies/terms\n**개인정보처리방침** | /policies/privacy\n\n법적고지 | /boards/notice/2");
        set(FooterExtras.LINKS, saved.orElseThrow());
        assertThat(extras.footerLinks()).extracting(FooterLink::title, FooterLink::emphasized, FooterLink::newRow).containsExactly(
                tuple("이용약관", false, false), tuple("개인정보처리방침", true, false), tuple("법적고지", false, true));
    }

    @Test
    void aNewSiteStartsWithThePolicyLinks() {
        assertThat(extras.siteSettings().getFirst().defaultValue()).isEqualTo(FooterExtras.DEFAULT_LINKS);
        set(FooterExtras.LINKS, FooterExtras.DEFAULT_LINKS);
        assertThat(extras.footerLinks()).extracting(FooterLink::href, FooterLink::emphasized).containsExactly(
                tuple("/policies/terms", false), tuple("/policies/privacy", true), tuple("/policies/email_refusal", false));
    }

    @Test
    void theTopLineHasLinksAndText() {
        set(FooterExtras.TOP, "처음 오시는 분을 위한 안내 | /boards/notice/1\n제휴 문의(이메일: help@example.com)\n공지사항 | /boards/notice");
        assertThat(extras.top()).containsExactly(new FooterExtras.Item("처음 오시는 분을 위한 안내", "/boards/notice/1"),
                new FooterExtras.Item("제휴 문의(이메일: help@example.com)", null), new FooterExtras.Item("공지사항", "/boards/notice"));
        assertThat(extras.siteSettings().get(2).normalizer().apply("나쁜 | javascript:x")).isEmpty();
    }

    @Test
    void onlyNamedPathsOrWebAddressesAreSavedAsLinks() {
        var links = extras.siteSettings().get(0).normalizer();
        assertThat(links.apply("법적고지 | /policy")).isPresent();
        assertThat(links.apply("법적고지 | javascript:alert(1)")).isEmpty();
        assertThat(links.apply(" | /policy")).isEmpty();
    }
}
