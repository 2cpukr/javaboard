package com.javaboard.service.visitor;

import com.javaboard.config.StorageTimeZone;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import static org.assertj.core.api.Assertions.assertThat;

/** The day's mark a browser is given so it is counted once ({@link DailyMark}): today's, given here, and nothing else. */
class DailyMarkTest {

    private static final StorageTimeZone ZONE = new StorageTimeZone("Asia/Seoul");
    private final DailyMark marks = new DailyMark(ZONE);

    private static MockHttpServletRequest carrying(String mark) {
        var request = new MockHttpServletRequest();
        request.addHeader(DailyMark.HEADER, mark);
        return request;
    }

    private static String today() {
        return DateTimeFormatter.BASIC_ISO_DATE.format(LocalDate.now(ZoneId.of("Asia/Seoul")));
    }

    private static String given(DailyMark marks) {
        var app = new MockHttpServletRequest();
        app.addHeader(AppPlatform.HEADER, "android");
        var response = new MockHttpServletResponse();
        marks.give(app, response);
        return response.getHeader(DailyMark.HEADER);
    }

    @Test
    void aBrowserGetsACookieForTheDayThatScriptsCannotRead() {
        var response = new MockHttpServletResponse();
        marks.give(new MockHttpServletRequest(), response);
        var cookie = response.getCookie(DailyMark.COOKIE);
        assertThat(cookie.getMaxAge()).isBetween(1, 86_401);
        assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).contains("HttpOnly", "SameSite=Lax", "Path=/");
        assertThat(response.getHeader(DailyMark.HEADER)).as("the header is for the app").isNull();

        var request = new MockHttpServletRequest();
        request.setCookies(cookie);
        assertThat(marks.of(request)).hasValue(cookie.getValue());
        assertThat(marks.of(new MockHttpServletRequest())).isEmpty();
    }

    @Test
    void theAppCarriesItInAHeaderAndEachIsAnother() {
        var mark = given(marks);
        assertThat(mark).startsWith(today() + ".").isNotEqualTo(given(marks));
        assertThat(marks.of(carrying(mark))).hasValue(mark);
    }

    @Test
    void aMadeUpChangedOldOrForeignMarkIsNone() {
        var mark = given(marks);
        var parts = mark.split("\\.");
        for (var bad : new String[]{"", ".", "a.b.c", today() + ".x.y", today() + "." + parts[1], parts[0] + ".other." + parts[2],
                "20200101." + parts[1] + "." + parts[2], mark + "A", mark + "=", mark.repeat(5), given(new DailyMark(ZONE))}) {
            assertThat(marks.of(carrying(bad))).as(bad).isEmpty();
        }
    }
}
