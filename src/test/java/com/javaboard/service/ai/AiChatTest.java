package com.javaboard.service.ai;

import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.system.AdminAlerts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The administrator says which AI is asked, and what happens when it does not answer. */
class AiChatTest {

    private final AiService openAi = service("openai");
    private final AiService deepSeek = service("deepseek");
    private final AdminAlerts alerts = mock();
    private final AiUsage usage = mock();
    private final Map<String, String> stored = new HashMap<>();
    private final SettingCache settings = settings();
    private final AiServices services = new AiServices(List.of(openAi, deepSeek));
    private final AiModels models = new AiModels(settings, services, "", "", "");
    private final AiChat ai = new AiChat(settings, models, services, alerts, usage);
    private final AiModelChoice use = models.ofFeature(settings, "job.model", "일");

    private SettingCache settings() {
        SiteSettingRepository repository = mock();
        when(repository.findById(any())).thenAnswer(call -> Optional.ofNullable(stored.get(call.<String>getArgument(0)))
                .map(value -> new SiteSetting(call.getArgument(0), value, "STRING", "")));
        return new SettingCache(repository, Duration.ZERO);
    }

    private static AiService service(String id) {
        AiService service = mock();
        when(service.id()).thenReturn(id);
        when(service.name()).thenReturn(id);
        when(service.keyName()).thenReturn("KEY_OF_" + id);
        return service;
    }

    @BeforeEach
    void bothAnswer() {
        for (var service : List.of(openAi, deepSeek)) {
            when(service.configured()).thenReturn(true);
            var answer = JsonMapper.builder().build().createObjectNode().put("by", service.id());
            when(service.ask(any(), any(), any(), any(), anyInt())).thenReturn(new AiAnswer(answer, 10, 2, null));
        }
        stored.put(AiModels.KEY, "openai/small 0.1 0.5\nopenai/large 10 50\ndeepseek/flash 0.3 1.2");
    }

    private void choose(String one, String other) {
        stored.put(AiChat.FIRST_KEY, one);
        stored.put(AiChat.SECOND_KEY, other);
    }

    private String answeredBy(String one, String other) {
        choose(one, other);
        return ai.ask(use, id -> "규칙 " + id, "질문", 100).path("by").asString();
    }

    @Test
    void onlyTheFirstIsAskedWhileItAnswers() {
        assertThat(answeredBy("openai", "deepseek")).isEqualTo("openai");
        assertThat(answeredBy("deepseek", "openai")).isEqualTo("deepseek");
        assertThat(answeredBy("deepseek", "none")).isEqualTo("deepseek");
        verify(openAi, times(1)).ask(any(), any(), any(), any(), anyInt());
    }

    @Test
    void theOtherStandsInOnlyWhereItIsAllowed() {
        when(openAi.ask(any(), any(), any(), any(), anyInt())).thenThrow(new AiChat.Unavailable("HTTP 503"));
        assertThat(answeredBy("openai", "deepseek")).isEqualTo("deepseek");
        assertThatThrownBy(() -> answeredBy("openai", "none")).isInstanceOf(AiChat.Unavailable.class);
        verify(alerts, never()).raise(any(), any(), any(), any());
    }

    @Test
    void eachIsToldItsOwnRulesAndEveryCallIsCounted() {
        when(openAi.ask(any(), any(), any(), any(), anyInt())).thenThrow(new AiChat.Unavailable("HTTP 503"));
        answeredBy("openai", "deepseek");
        verify(openAi).ask("small", "규칙 openai", "질문", List.of(), 100);
        verify(deepSeek).ask("flash", "규칙 deepseek", "질문", List.of(), 100);
        verify(usage).failed("openai");
        verify(usage).answered(argThat(model -> model.id().equals("deepseek/flash")), any());
    }

    @Test
    void tryingOneAsksOnlyThatOneAndAlertsNobody() {
        choose("deepseek", "none");
        assertThat(ai.askOne(models.find("openai/large").orElseThrow(), "시험", "질문", 100).json().path("by").asString()).isEqualTo("openai");
        when(openAi.ask(any(), any(), any(), any(), anyInt())).thenThrow(new AiChat.Refused(401));
        assertThatThrownBy(() -> ai.askOne(models.find("openai/large").orElseThrow(), "시험", "질문", 100)).isInstanceOf(AiChat.Refused.class);
        when(openAi.configured()).thenReturn(false);
        assertThatThrownBy(() -> ai.askOne(models.find("openai/large").orElseThrow(), "시험", "질문", 100)).isInstanceOf(AiChat.Unavailable.class);
        verify(deepSeek, never()).ask(any(), any(), any(), any(), anyInt());
        verify(alerts, never()).raise(any(), any(), any(), any());
        verify(usage, times(1)).failed("openai");
    }

    @Test
    void aRefusalIsReportedEvenWhenTheOtherAnswered() {
        when(openAi.ask(any(), any(), any(), any(), anyInt())).thenThrow(new AiChat.Refused(401));
        assertThat(answeredBy("openai", "deepseek")).isEqualTo("deepseek");
        verify(alerts).raise(eq(AiChat.ALERT), eq("openai/small"), any(), contains("KEY_OF_openai"));
        assertThatThrownBy(() -> answeredBy("openai", "none")).isInstanceOf(AiChat.Refused.class);
    }

    /** A model that takes no pictures refuses with 400: the words alone are asked about. A bad key is no such reason. */
    @Test
    void anAiThatTakesNoPicturesIsAskedWithout() {
        var pictures = List.of(new AiImage("image/png", new byte[] {1}));
        choose("openai", "none");
        when(openAi.ask(any(), any(), any(), eq(pictures), anyInt())).thenThrow(new AiChat.Refused(400));
        assertThat(ai.ask(use, id -> "규칙", "질문", pictures, 100).path("by").asString()).isEqualTo("openai");
        verify(openAi).ask("small", "규칙", "질문", List.of(), 100);
        verify(alerts, never()).raise(any(), any(), any(), any());

        doThrow(new AiChat.Refused(401)).when(openAi).ask(any(), any(), any(), eq(pictures), anyInt());
        assertThatThrownBy(() -> ai.ask(use, id -> "규칙", "질문", pictures, 100)).isInstanceOf(AiChat.Refused.class);
        verify(openAi, times(1)).ask("small", "규칙", "질문", List.of(), 100);
    }

    @Test
    void itIsAskedAgainLaterWhenOneOfThemWasOnlyBusy() {
        when(openAi.ask(any(), any(), any(), any(), anyInt())).thenThrow(new AiChat.Refused(402));
        when(deepSeek.ask(any(), any(), any(), any(), anyInt())).thenThrow(new AiChat.Unavailable("HTTP 429"));
        assertThatThrownBy(() -> answeredBy("openai", "deepseek")).isInstanceOf(AiChat.Unavailable.class);
        assertThatThrownBy(() -> answeredBy("deepseek", "openai")).isInstanceOf(AiChat.Unavailable.class);
    }

    @Test
    void anAiWithoutAKeyIsPassedOverAndNamedOnTheSettingsScreen() {
        when(openAi.configured()).thenReturn(false);
        assertThat(answeredBy("openai", "deepseek")).isEqualTo("deepseek");
        assertThat(ai.configured(use)).isTrue();
        choose("openai", "none");
        assertThat(ai.configured(use)).isFalse();
        assertThat(ai.warning(AiChat.FIRST_KEY, "openai")).get().asString().contains("KEY_OF_openai");
        assertThat(ai.warning(AiChat.SECOND_KEY, "deepseek")).isEmpty();
        assertThat(ai.warning(AiChat.SECOND_KEY, "none")).isEmpty();
        assertThat(ai.warning("link_summary.enabled", "true")).isEmpty();
    }

    @Test
    void theOneInUseIsTheFirstWithAKey() {
        choose("openai", "deepseek");
        assertThat(ai.usedFirst(use)).map(AiModels.Model::id).contains("openai/small");
        when(openAi.configured()).thenReturn(false);
        assertThat(ai.usedFirst(use)).map(AiModels.Model::id).contains("deepseek/flash");
        assertThat(ai.ready()).extracting(AiModels.Model::id).containsExactly("deepseek/flash");
        when(deepSeek.configured()).thenReturn(false);
        assertThat(ai.usedFirst(use)).isEmpty();
    }

    @Test
    void aFeatureMayHaveAModelOfItsOwn() {
        stored.put("job.model", "openai/large");
        assertThat(answeredBy("deepseek/flash", "none")).isEqualTo("openai");
        verify(openAi).ask(eq("large"), any(), any(), any(), anyInt());
        verify(deepSeek, never()).ask(any(), any(), any(), any(), anyInt());
        assertThat(models.used("openai/large")).isTrue();
        assertThat(models.used("openai/small")).isFalse();

        when(openAi.ask(any(), any(), any(), any(), anyInt())).thenThrow(new AiChat.Unavailable("HTTP 503"));
        assertThatThrownBy(() -> answeredBy("deepseek/flash", "none")).as("the one it does not ask is no stand-in").isInstanceOf(AiChat.Unavailable.class);
        assertThat(answeredBy("openai/small", "deepseek/flash")).isEqualTo("deepseek");

        stored.put("job.model", "openai/gone");
        assertThat(use.get()).as("no longer on the list").isEqualTo(AiModelChoice.SAME);
    }

    @Test
    void aListThatCannotBeReadIsTheOneAtFirst() {
        for (var bad : new String[]{"", "openai/x 1", "other/x 1 1", "openai/x 1 1\nopenai/x 2 2", "openai/x 1 1001", "openai 1 1"}) {
            stored.put(AiModels.KEY, bad);
            assertThat(models.all()).as(bad).extracting(AiModels.Model::id)
                    .containsExactly("openai/gpt-6-luna", "deepseek/deepseek-flash", "claude/claude-haiku-5-5");
        }
        assertThat(models.offered()).extracting(SiteSettingDefinition.Choice::label)
                .containsExactly("OpenAI gpt-6-luna", "DeepSeek deepseek-flash", "Claude claude-haiku-5-5 (키 없음)");
    }

    @Test
    void whatACallCosts() {
        assertThat(models.find("deepseek").orElseThrow().micros(3000, 120)).isEqualTo(1044);
        assertThat(AiModels.price("0.00")).contains(BigDecimal.ZERO);
        assertThat(AiModels.price("1000.0")).map(BigDecimal::toPlainString).contains("1000");
    }
}
