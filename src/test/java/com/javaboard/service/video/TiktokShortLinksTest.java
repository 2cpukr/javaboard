package com.javaboard.service.video;

import com.javaboard.exception.BusinessException;
import com.javaboard.support.FakeTiktok;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The video behind TikTok's short addresses, asked of TikTok only (a stand-in here). */
class TiktokShortLinksTest {

    private final FakeTiktok site = new FakeTiktok();
    private final TiktokShortLinks links = new TiktokShortLinks(site.site());

    @AfterEach
    void stop() {
        site.close();
    }

    @ParameterizedTest
    @CsvSource({"https://vt.tiktok.com/ZSvideo1/, https://www.tiktok.com/@/video/7234567890123456789",
            "https://vm.tiktok.com/ZSnamed1, https://www.tiktok.com/@some.user/video/7234567890123456789",
            "https://vt.tiktok.com/ZSagain1/, https://www.tiktok.com/@some.user/video/7234567890123456789"})
    void aShortAddressGivesItsVideoWithoutWhoSharedIt(String address, String video) {
        assertThat(links.video(address, "url").url()).isEqualTo(video);
    }

    @Test
    void aFullAddressIsNotAskedAbout() {
        assertThat(links.video("https://www.tiktok.com/@some.user/video/7234567890123456789?q=1", "url").id())
                .isEqualTo(FakeTiktok.VIDEO);
        assertThat(site.asked).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"ZSgone11, 1", "ZSphoto1, 1", "ZSaway11, 1", "ZSunknown1, 1", "ZSloop11, 3"})
    void anythingButAVideoIsRefusedAndNeverFollowedElsewhere(String code, int questions) {
        refused("https://vt.tiktok.com/" + code + "/", TiktokShortLinks.NO_VIDEO);
        assertThat(site.asked).hasSize(questions).allMatch(asked -> asked.startsWith("GET /" + code));
    }

    @Test
    void noAnswerIsSaidAsSuch() {
        refused("https://vt.tiktok.com/ZSbusy111/", TiktokShortLinks.NO_ANSWER);
        site.close();
        refused("https://vt.tiktok.com/ZSvideo1/", TiktokShortLinks.NO_ANSWER);
    }

    @Test
    void otherAddressesAreNotAskedAbout() {
        refused("https://evil.example/ZSvideo1/", TiktokShortLinks.NOT_A_LINK);
        refused("https://youtu.be/dQw4w9WgXcQ", TiktokShortLinks.NOT_A_LINK);
        assertThat(site.asked).isEmpty();
    }

    private void refused(String address, String reason) {
        assertThatThrownBy(() -> links.video(address, "url")).isInstanceOf(BusinessException.class).hasMessage(reason);
    }
}
