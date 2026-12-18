package com.javaboard.service.board;

import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.repository.settings.SiteSettingRepository;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** "수정됨" shows only for a real change, and only for the site setting's days after it. */
class EditedMarkTest {

    private static final Instant WRITTEN = Instant.parse("2026-12-01T00:00:00Z");
    private static final Instant EDITED = WRITTEN.plus(Duration.ofHours(1));

    private final SiteSettingRepository settings = mock(SiteSettingRepository.class);

    private EditedMark mark(String days) {
        when(settings.findById(EditedMark.KEY)).thenReturn(Optional.ofNullable(days)
                .map(value -> new SiteSetting(EditedMark.KEY, value, "NUMBER", "")));
        return new EditedMark(settings, Duration.ZERO);
    }

    @Test
    void showsForThirtyDaysAfterTheEditByDefault() {
        var mark = mark(null);
        assertThat(mark.shows(WRITTEN, WRITTEN.plusSeconds(1), EDITED)).as("saved with the post").isFalse();
        assertThat(mark.shows(WRITTEN, EDITED, EDITED.plus(Duration.ofDays(29)))).isTrue();
        assertThat(mark.shows(WRITTEN, EDITED, EDITED.plus(Duration.ofDays(30)))).as("a month on it reads as written").isFalse();
    }

    @Test
    void theAdministratorChoosesTheDaysOrNever() {
        assertThat(mark("3").shows(WRITTEN, EDITED, EDITED.plus(Duration.ofDays(2)))).isTrue();
        assertThat(mark("3").shows(WRITTEN, EDITED, EDITED.plus(Duration.ofDays(3)))).isFalse();
        assertThat(mark("0").shows(WRITTEN, EDITED, EDITED)).isFalse();
    }
}
