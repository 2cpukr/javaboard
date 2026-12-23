package com.javaboard.service.collection.visits;

import com.javaboard.dto.collection.CollectionVisitsView.Bar;
import com.javaboard.service.visitor.SearchBot;
import com.javaboard.service.visitor.VisitorAgent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Where a visitor came from, which robot it is and how the days are drawn. */
class VisitPartsTest {

    @ParameterizedTest
    @CsvSource(delimiter = ';', nullValues = "none", value = {
            "https://www.google.com/search?q=비밀 검색어|x; google.com",
            "https://search.naver.com/search.naver?query=%EB%9E%99; search.naver.com",
            "http://Clien.NET:8080/board; clien.net",
            "https://www.example.org/collections/abc; @here",
            "http://192.168.1.10/a; ''",
            "http://localhost/a; ''",
            "http://[::1]/a; ''",
            "android-app://com.google.android.gm/; ''",
            "https://a.b<script>/; ''",
            "none; ''"})
    void aSourceIsTheSitesNameOnly(String referer, String source) {
        assertThat(VisitSource.of(referer, "https://example.org")).isEqualTo(source);
    }

    @Test
    void aNameTooLongForItsColumnIsUnknown() {
        assertThat(VisitSource.host("https://" + "a.".repeat(60) + "com/")).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html) | GOOGLE",
            "Mozilla/5.0 (compatible; Yeti/1.1; +https://naver.me/spd) | NAVER",
            "Mozilla/5.0 (compatible; bingbot/2.0; +http://www.bing.com/bingbot.htm) | BING",
            "Mozilla/5.0 (compatible; Daum/4.1; +http://cs.daum.net/faq/15/4118.html) | DAUM",
            "Mozilla/5.0 (compatible; GPTBot/1.2; +https://openai.com/gptbot) | OPENAI",
            "facebookexternalhit/1.1 | OTHER"})
    void robotsAreKnownByName(String line, String bot) {
        assertThat(VisitorAgent.isRobot(line)).isTrue();
        assertThat(SearchBot.of(line)).isEqualTo(SearchBot.valueOf(bot));
    }

    @Test
    void theDaumAppIsAPerson() {
        assertThat(VisitorAgent.isRobot("Mozilla/5.0 (Linux; Android 15) Chrome/140.0 Mobile Safari/537.36 DaumApps/7.9")).isFalse();
    }

    @Test
    void daysAndMonthsAreDrawnUpToToday() {
        var today = LocalDate.of(2026, 3, 1);
        var days = Map.of(today, 5L, today.minusDays(1), 10L, today.minusDays(40), 7L, today.minusMonths(12), 100L);
        var week = VisitChart.WEEK.draw(days, today).bars();
        assertThat(week).hasSize(7).allMatch(Bar::axis);
        assertThat(week.getLast()).isEqualTo(new Bar("03-01", 5, 92.86, 57, true, true, "middle", 92.86));
        assertThat(week.get(5)).returns("02-28", Bar::label).returns(14.0, Bar::y).returns(true, Bar::marked);

        var month = VisitChart.MONTH.draw(days, today).bars();
        assertThat(month).hasSize(30).filteredOn(Bar::axis).extracting(Bar::label)
                .containsExactly("01-31", "02-07", "02-15", "02-22", "03-01");
        assertThat(month.getLast()).returns("end", Bar::anchor).returns(100.0, Bar::textX);

        var year = VisitChart.YEAR.draw(days, today).bars();
        assertThat(year).hasSize(12);
        assertThat(year.getFirst().label()).isEqualTo("25-04");
        assertThat(year).extracting(Bar::visits).endsWith(7L, 10L, 5L).startsWith(0L);
        assertThat(VisitChart.of("all")).isEqualTo(VisitChart.MONTH);
        assertThat(VisitChart.MONTH.draw(Map.of(), today).bars()).allMatch(bar -> bar.y() == 100 && !bar.marked());
    }
}
