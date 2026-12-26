package com.javaboard.service.ratelimit;

import com.javaboard.domain.ratelimit.AgentKind;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** What a throttled request says it was sent by, as an administrator reads it. */
class RequestAgentTest {

    private static final String CHROME = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0 Safari/537.36";
    private static final String GOOGLEBOT = "Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)";

    private static String text(String userAgent) {
        var agent = RequestAgent.of(userAgent);
        return RequestAgent.text(agent.kind(), agent.name());
    }

    @Test
    void programsRobotsAndBrowsersAreToldApart() {
        assertThat(text("python-requests/2.32.3")).isEqualTo("프로그램 (python-requests)");
        assertThat(text("curl/8.5.0")).isEqualTo("프로그램 (curl)");
        assertThat(text(null)).isEqualTo("프로그램 (이름 없음)");
        assertThat(text(GOOGLEBOT)).startsWith("검색 로봇 (").contains("구글");
        assertThat(text("Mozilla/5.0 (compatible; GPTBot/1.2; +https://openai.com/gptbot)")).as("brings no visitors").isEqualTo("로봇 (챗GPT봇)");
        assertThat(RequestAgent.of(CHROME).kind()).isEqualTo(AgentKind.BROWSER);
        assertThat(text(CHROME)).contains("Chrome", "Windows");
    }

    @Test
    void aNameIsShortAndHoldsNoHiddenCharacters() {
        assertThat(RequestAgent.of("x".repeat(500) + "/1").name()).hasSizeLessThanOrEqualTo(RequestAgent.MAX_NAME);
        assertThat(RequestAgent.of("ab\u202Ecd/1").name()).doesNotContain("\u202E");
    }

    @Test
    void severalBrowsersAtOneAddressMayBeManyPeople() {
        var chrome = RequestAgent.of(CHROME);
        var firefox = RequestAgent.of("Mozilla/5.0 (X11; Linux x86_64; rv:130.0) Gecko/20100101 Firefox/130.0");
        var both = RequestAgent.together(List.of(chrome, firefox));
        assertThat(both.kind()).isEqualTo(AgentKind.BROWSERS);
        assertThat(RequestAgent.caution(both.kind(), both.name())).contains("회사·학교");
        assertThat(RequestAgent.together(List.of(chrome))).isEqualTo(chrome);
        assertThat(RequestAgent.caution(chrome.kind(), chrome.name())).isNull();
        var google = RequestAgent.of(GOOGLEBOT);
        assertThat(RequestAgent.caution(google.kind(), google.name())).contains("검색에서 빠질 수 있음");
    }
}
