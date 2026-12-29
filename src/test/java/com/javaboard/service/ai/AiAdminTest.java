package com.javaboard.service.ai;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.ai.AiUsageDayRepository;
import com.javaboard.repository.security.AdminUserRepository;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** The screens AI 설정 and AI 사용 통계. Usernames start with "aiadm-". */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AiAdminTest extends BoardWebTest {

    @Autowired
    private AiUsage usage;

    @Autowired
    private AiPrices prices;

    @Autowired
    private AiUsageDayRepository days;

    @Autowired
    private StorageTimeZone storageTimeZone;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @BeforeAll
    void seed() {
        siteSettings().keep(AiChat.FIRST_KEY, AiChat.SECOND_KEY, AiPrices.inputKey("openai"), AiPrices.outputKey("openai"));
        adminUserRepository.save(new AdminUser(userRepository.save(new User("aiadm-super", passwordEncoder.encode(PASSWORD))),
                AdminRole.SUPER_ADMIN));
    }

    private int put(String path, String json) throws Exception {
        return sendJson("PUT", "/api/admin/ai/" + path, "aiadm-super", PASSWORD, json).statusCode();
    }

    private String page(String path) throws Exception {
        var client = browser();
        login(client, "aiadm-super", PASSWORD);
        return get(client, path).body();
    }

    private static AiAnswer answer(long input, long output) {
        return new AiAnswer(JsonMapper.builder().build().createObjectNode(), input, output);
    }

    @Test
    void theAiToUseIsChosenHereAndAKeyIsOnlySaidToBeThere() throws Exception {
        assertThat(put("choice", "{\"first\":\"claude\",\"second\":\"none\"}")).isEqualTo(204);
        assertThat(page("/admin/ai")).contains("AI별 키와 단가", "claude-haiku-5-5", "키 없음", "title=\"JAVABOARD_CLAUDE_API_KEY\"")
                .containsPattern("name=\"first\" value=\"claude\"[^>]*checked")
                .containsPattern("name=\"second\" value=\"none\"[^>]*checked");
        assertThat(put("choice", "{\"first\":\"other\",\"second\":\"none\"}")).isEqualTo(400);
        assertThat(put("choice", "{}")).isEqualTo(400);
        assertThat(page("/admin/settings")).contains("href=\"/admin/ai\"");
    }

    @Test
    void theCostIsEstimatedAtThePriceOfTheMomentAndAddedUpByDay() throws Exception {
        days.deleteAll();
        assertThat(put("prices", "{\"prices\":{\"openai\":{\"input\":\"0.10\",\"output\":\"0.5\"}}}")).isEqualTo(204);
        usage.answered("openai", answer(1_000_000, 20_000));
        assertThat(put("prices", "{\"prices\":{\"openai\":{\"input\":\"2\",\"output\":\"4.25\"}}}")).isEqualTo(204);
        usage.answered("openai", answer(1_000_000, 0));
        usage.failed("openai");
        usage.answered("deepseek", answer(500, 10));

        var html = page("/admin/ai-usage");
        assertThat(html).contains("$2.110", "2,000,000", "20,000", "OpenAI", "DeepSeek",
                LocalDate.now(storageTimeZone.zone()).toString());
        assertThat(html).containsPattern("total-calls[^>]*>4<").containsPattern("total-failures[^>]*>1<");
        assertThat(page("/admin/ai-usage?from=2020-01-01&to=2020-01-02")).contains("이 기간에 AI를 부르지 않았습니다.");
    }

    @Test
    void badPricesAreRefused() throws Exception {
        for (var bad : new String[]{"-1", "1e3", "1000.1", "0.00001", "", "비쌈"}) {
            assertThat(put("prices", "{\"prices\":{\"openai\":{\"input\":\"%s\",\"output\":\"1\"}}}".formatted(bad))).as(bad).isEqualTo(400);
        }
        assertThat(AiPrices.normalize("0.00")).contains("0");
        assertThat(AiPrices.normalize("1000")).contains("1000");
        assertThat(prices.micros("deepseek", 3000, 120)).isEqualTo(1044);
    }

    /** The first calls of a day come at once: one row, none lost. */
    @Test
    void callsAtTheSameTimeAreAllCounted() {
        days.deleteAll();
        CompletableFuture.allOf(IntStream.range(0, 8).mapToObj(i -> CompletableFuture.runAsync(
                () -> usage.answered("claude", answer(1, 1)))).toArray(CompletableFuture[]::new)).join();
        assertThat(days.findAll()).singleElement().satisfies(day -> assertThat(day.getCalls()).isEqualTo(8));
    }
}
