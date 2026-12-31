package com.javaboard.service.ai;

import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.system.AdminAlerts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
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
    @SuppressWarnings("unchecked")
    private final CachedSetting<String> first = mock(CachedSetting.class);
    @SuppressWarnings("unchecked")
    private final CachedSetting<String> second = mock(CachedSetting.class);
    private final AiChat ai = new AiChat(first, second, alerts, usage, List.of(openAi, deepSeek));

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
            when(service.ask(any(), any(), any(), anyInt())).thenReturn(new AiAnswer(answer, 10, 2));
        }
    }

    private void choose(String one, String other) {
        when(first.get()).thenReturn(one);
        when(second.get()).thenReturn(other);
    }

    private String answeredBy(String one, String other) {
        choose(one, other);
        return ai.ask(id -> "규칙 " + id, "질문", 100).path("by").asString();
    }

    @Test
    void onlyTheFirstIsAskedWhileItAnswers() {
        assertThat(answeredBy("openai", "deepseek")).isEqualTo("openai");
        assertThat(answeredBy("deepseek", "openai")).isEqualTo("deepseek");
        assertThat(answeredBy("deepseek", "none")).isEqualTo("deepseek");
        verify(openAi, times(1)).ask(any(), any(), any(), anyInt());
    }

    @Test
    void theOtherStandsInOnlyWhereItIsAllowed() {
        when(openAi.ask(any(), any(), any(), anyInt())).thenThrow(new AiChat.Unavailable("HTTP 503"));
        assertThat(answeredBy("openai", "deepseek")).isEqualTo("deepseek");
        assertThatThrownBy(() -> answeredBy("openai", "none")).isInstanceOf(AiChat.Unavailable.class);
        verify(alerts, never()).raise(any(), any(), any(), any());
    }

    @Test
    void eachIsToldItsOwnRulesAndEveryCallIsCounted() {
        when(openAi.ask(any(), any(), any(), anyInt())).thenThrow(new AiChat.Unavailable("HTTP 503"));
        answeredBy("openai", "deepseek");
        verify(openAi).ask("규칙 openai", "질문", List.of(), 100);
        verify(deepSeek).ask("규칙 deepseek", "질문", List.of(), 100);
        verify(usage).failed("openai");
        verify(usage).answered(eq("deepseek"), any());
    }

    @Test
    void tryingOneAsksOnlyThatOneAndAlertsNobody() {
        choose("deepseek", "none");
        assertThat(ai.askOne("openai", "시험", "질문", 100).json().path("by").asString()).isEqualTo("openai");
        when(openAi.ask(any(), any(), any(), anyInt())).thenThrow(new AiChat.Refused(401));
        assertThatThrownBy(() -> ai.askOne("openai", "시험", "질문", 100)).isInstanceOf(AiChat.Refused.class);
        when(openAi.configured()).thenReturn(false);
        assertThatThrownBy(() -> ai.askOne("openai", "시험", "질문", 100)).isInstanceOf(AiChat.Unavailable.class);
        verify(deepSeek, never()).ask(any(), any(), any(), anyInt());
        verify(alerts, never()).raise(any(), any(), any(), any());
        verify(usage, times(1)).failed("openai");
    }

    @Test
    void aRefusalIsReportedEvenWhenTheOtherAnswered() {
        when(openAi.ask(any(), any(), any(), anyInt())).thenThrow(new AiChat.Refused(401));
        assertThat(answeredBy("openai", "deepseek")).isEqualTo("deepseek");
        verify(alerts).raise(eq(AiChat.ALERT), eq("openai"), any(), contains("KEY_OF_openai"));
        assertThatThrownBy(() -> answeredBy("openai", "none")).isInstanceOf(AiChat.Refused.class);
    }

    /** A model that takes no pictures refuses with 400: the words alone are asked about. A bad key is no such reason. */
    @Test
    void anAiThatTakesNoPicturesIsAskedWithout() {
        var pictures = List.of(new AiImage("image/png", new byte[] {1}));
        choose("openai", "none");
        when(openAi.ask(any(), any(), eq(pictures), anyInt())).thenThrow(new AiChat.Refused(400));
        assertThat(ai.ask(id -> "규칙", "질문", pictures, 100).path("by").asString()).isEqualTo("openai");
        verify(openAi).ask("규칙", "질문", List.of(), 100);
        verify(alerts, never()).raise(any(), any(), any(), any());

        doThrow(new AiChat.Refused(401)).when(openAi).ask(any(), any(), eq(pictures), anyInt());
        assertThatThrownBy(() -> ai.ask(id -> "규칙", "질문", pictures, 100)).isInstanceOf(AiChat.Refused.class);
        verify(openAi, times(1)).ask("규칙", "질문", List.of(), 100);
    }

    @Test
    void itIsAskedAgainLaterWhenOneOfThemWasOnlyBusy() {
        when(openAi.ask(any(), any(), any(), anyInt())).thenThrow(new AiChat.Refused(402));
        when(deepSeek.ask(any(), any(), any(), anyInt())).thenThrow(new AiChat.Unavailable("HTTP 429"));
        assertThatThrownBy(() -> answeredBy("openai", "deepseek")).isInstanceOf(AiChat.Unavailable.class);
        assertThatThrownBy(() -> answeredBy("deepseek", "openai")).isInstanceOf(AiChat.Unavailable.class);
    }

    @Test
    void anAiWithoutAKeyIsPassedOverAndNamedOnTheSettingsScreen() {
        when(openAi.configured()).thenReturn(false);
        assertThat(answeredBy("openai", "deepseek")).isEqualTo("deepseek");
        assertThat(ai.configured()).isTrue();
        choose("openai", "none");
        assertThat(ai.configured()).isFalse();
        assertThat(ai.warning(AiChat.FIRST_KEY, "openai")).get().asString().contains("KEY_OF_openai");
        assertThat(ai.warning(AiChat.SECOND_KEY, "deepseek")).isEmpty();
        assertThat(ai.warning(AiChat.SECOND_KEY, "none")).isEmpty();
        assertThat(ai.warning("link_summary.enabled", "true")).isEmpty();
    }

    @Test
    void theOneInUseIsTheFirstWithAKey() {
        choose("openai", "deepseek");
        assertThat(ai.usedFirst()).contains("openai");
        when(openAi.configured()).thenReturn(false);
        assertThat(ai.usedFirst()).contains("deepseek");
        when(deepSeek.configured()).thenReturn(false);
        assertThat(ai.usedFirst()).isEmpty();
    }
}
