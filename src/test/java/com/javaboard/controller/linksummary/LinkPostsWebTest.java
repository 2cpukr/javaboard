package com.javaboard.controller.linksummary;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.service.ai.AiChat;
import com.javaboard.service.linksummary.LinkSummarySettings;
import com.javaboard.service.linksummary.PageReader;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.json.JsonMapper;

import java.net.http.HttpClient;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.when;

/** Posts with links in them, whose pages and AI are made up: every link leads to one newspaper's article. */
abstract class LinkPostsWebTest extends BoardWebTest {

    @MockitoBean
    protected PageReader pages;

    @MockitoBean
    protected AiChat ai;

    @BeforeEach
    void turnOn() {
        siteSettings().put(LinkSummarySettings.ENABLED_KEY, true);
        siteSettings().put(LinkSummarySettings.DETAIL_KEY, true);
        siteSettings().put(LinkSummarySettings.EXCLUDED_KEY, "");
        siteSettings().put(LinkSummarySettings.LIMIT_KEY, 300);
        siteSettings().put(LinkSummarySettings.RETRY_KEY, "10분, 30분, 1시간, 6시간, 24시간");
        when(ai.configured(any())).thenReturn(true);
        when(pages.read(any(), any())).thenReturn(Optional.of("<title>신문</title><article>" + "기사 본문입니다. ".repeat(40) + "</article>"));
        tells("가나신문", "메모리 <값> 오름", "서버용 메모리 가격 15% 오름");
        clearInvocations(pages, ai);
    }

    /** What the AI answers from now on. */
    protected void tells(String source, String title, String summary) {
        when(ai.ask(any(), any(), anyString(), anyInt())).thenReturn(JsonMapper.builder().build().valueToTree(
                Map.of("readable", true, "source", source, "title", title, "summary", summary)));
    }

    protected String post(HttpClient client, Board board, String title, String content) throws Exception {
        var post = "/boards/" + board.getCode() + "/" + write(client, board, title, content);
        summarised();
        return post;
    }

    /** Waits for the links queued so far: they are read in the background. */
    protected void summarised() throws InterruptedException {
        var giveUp = Instant.now().plusSeconds(10);
        while (jdbcTemplate.queryForObject("SELECT COUNT(*) FROM outbox_jobs WHERE kind = 'LINK_SUMMARY'", Integer.class) > 0) {
            assertThat(Instant.now()).as("a link still waits").isBefore(giveUp);
            Thread.sleep(20);
        }
    }
}
