package com.javaboard.service.ai;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.repository.ai.AiUsageDayRepository;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import tools.jackson.databind.json.JsonMapper;

import java.net.URLEncoder;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;

/** The screens AI 설정 and AI 사용 통계. Usernames start with "aiadm-". */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestPropertySource(properties = "javaboard.ai.deepseek.api-key=test-key")
class AiAdminTest extends BoardWebTest {

    @Autowired
    private AiUsage usage;

    @Autowired
    private AiModels models;

    @MockitoSpyBean
    private AiChat ai;

    @Autowired
    private AiUsageDayRepository days;

    @Autowired
    private StorageTimeZone storageTimeZone;

    @BeforeAll
    void seed() {
        siteSettings().keep(AiChat.FIRST_KEY, AiChat.SECOND_KEY, AiModels.KEY, "link_summary.model");
        members().admin("aiadm-super", PASSWORD, AdminRole.SUPER_ADMIN);
    }

    private int put(String path, String json) throws Exception {
        return sendJson("PUT", "/api/admin/ai/" + path, "aiadm-super", PASSWORD, json).statusCode();
    }

    private String page(String path) throws Exception {
        var client = browser();
        login(client, "aiadm-super", PASSWORD);
        return get(client, path).body();
    }

    private AiModels.Model model(String company) {
        return models.find(company).orElseThrow();
    }

    private HttpResponse<String> add(String company, String name) throws Exception {
        return sendJson("POST", "/api/admin/ai/models", "aiadm-super", PASSWORD,
                "{\"ai\":\"%s\",\"name\":\"%s\",\"input\":\"2\",\"output\":\"10.0\"}".formatted(company, name));
    }

    private int remove(String id) throws Exception {
        return sendJson("DELETE", "/api/admin/ai/models?id=" + URLEncoder.encode(id, StandardCharsets.UTF_8), "aiadm-super", PASSWORD, "").statusCode();
    }

    private static AiAnswer answer(long input, long output) {
        return new AiAnswer(JsonMapper.builder().build().createObjectNode(), input, output, null);
    }

    @Test
    void theAiToUseIsChosenHereAndAKeyIsOnlySaidToBeThere() throws Exception {
        assertThat(put("choice", "{\"first\":\"claude/claude-haiku-5-5\",\"second\":\"none\"}")).isEqualTo(204);
        assertThat(page("/admin/ai")).contains("모델과 단가", "claude-haiku-5-5", "키 없음", "title=\"JAVABOARD_CLAUDE_API_KEY\"")
                .containsPattern("name=\"first\"(?s:.)*?value=\"claude/claude-haiku-5-5\"[^>]*selected")
                .containsPattern("name=\"second\"[^>]*>\\s*<option value=\"none\"[^>]*selected");
        assertThat(put("choice", "{\"first\":\"other\",\"second\":\"none\"}")).isEqualTo(400);
        assertThat(put("choice", "{}")).isEqualTo(400);
        assertThat(page("/admin/settings")).contains("href=\"/admin/ai\"");
    }

    @Test
    void theCostIsEstimatedAtThePriceOfTheMomentAndAddedUpByDay() throws Exception {
        days.deleteAll();
        assertThat(put("prices", "{\"prices\":{\"openai/gpt-6-luna\":{\"input\":\"0.10\",\"output\":\"0.5\"}}}")).isEqualTo(204);
        usage.answered(model("openai"), answer(1_000_000, 20_000));
        assertThat(put("prices", "{\"prices\":{\"openai/gpt-6-luna\":{\"input\":\"2\",\"output\":\"4.25\"}}}")).isEqualTo(204);
        usage.answered(model("openai"), answer(1_000_000, 0));
        usage.failed("openai");
        usage.answered(model("deepseek"), answer(500, 10));

        var html = page("/admin/ai-usage");
        assertThat(html).contains("$2.110", "2,000,000", "20,000", "OpenAI", "DeepSeek",
                LocalDate.now(storageTimeZone.zone()).toString());
        assertThat(html).containsPattern("total-calls[^>]*>4<").containsPattern("total-failures[^>]*>1<");
        assertThat(page("/admin/ai-usage?from=2020-01-01&to=2020-01-02")).contains("이 기간에 AI를 부르지 않았습니다.");
    }

    @Test
    void badPricesAreRefused() throws Exception {
        for (var bad : new String[]{"-1", "1e3", "1000.1", "0.00001", "", "비쌈"}) {
            assertThat(put("prices", "{\"prices\":{\"openai/gpt-6-luna\":{\"input\":\"%s\",\"output\":\"1\"}}}".formatted(bad))).as(bad).isEqualTo(400);
        }
    }

    /** The first calls of a day come at once: one row, none lost. */
    @Test
    void callsAtTheSameTimeAreAllCounted() {
        days.deleteAll();
        CompletableFuture.allOf(IntStream.range(0, 8).mapToObj(i -> CompletableFuture.runAsync(
                () -> usage.answered(model("claude"), answer(1, 1)))).toArray(CompletableFuture[]::new)).join();
        assertThat(days.findAll()).singleElement().satisfies(day -> assertThat(day.getCalls()).isEqualTo(8));
    }

    /** Only a model that answers gets on the list, and only one that nothing asks goes from it. */
    @Test
    void aModelIsAddedOnceItAnswers() throws Exception {
        assertThat(add("claude", "claude-sonnet-5-6").body()).as("no key here").contains("JAVABOARD_CLAUDE_API_KEY");
        doThrow(new AiChat.Refused(404)).when(ai).askOne(any(), anyString(), anyString(), anyInt());
        assertThat(add("deepseek", "deepseek-v44").body()).contains("이름의 모델이 없습니다(404)", "\"name\"");
        doReturn(answer(1, 1)).when(ai).askOne(any(), anyString(), anyString(), anyInt());
        assertThat(add("deepseek", "deepseek-v4-pro").body()).contains(AiAdminService.NOT_AS_TOLD);
        assertThat(models.all()).hasSize(3);

        doReturn(new AiAnswer(JsonMapper.builder().build().createObjectNode().put("ok", true), 1, 1, null)).when(ai).askOne(any(), anyString(), anyString(), anyInt());
        assertThat(add("deepseek", " deepseek-v4-pro ").statusCode()).isEqualTo(204);
        assertThat(lastAudit("SITE_SETTING_UPDATE").toString()).contains(AiModels.KEY);
        assertThat(add("deepseek", "deepseek-v4-pro").statusCode()).as("twice").isEqualTo(409);
        for (var bad : new String[]{"", "두 낱말", "a b", "x".repeat(81)}) {
            assertThat(add("deepseek", bad).statusCode()).as(bad).isEqualTo(400);
        }
        assertThat(page("/admin/ai")).contains("DeepSeek deepseek-v4-pro", "data-id=\"deepseek/deepseek-v4-pro\"", "쓰는 중");

        siteSettings().put("link_summary.model", "deepseek/deepseek-v4-pro");
        assertThat(remove("deepseek/deepseek-v4-pro")).as("AI 링크 요약 asks it").isEqualTo(409);
        siteSettings().put("link_summary.model", "same");
        assertThat(remove("deepseek/deepseek-v4-pro")).isEqualTo(204);
        assertThat(remove("deepseek/deepseek-v4-pro")).isEqualTo(404);
        assertThat(models.all()).hasSize(3);
    }
}
