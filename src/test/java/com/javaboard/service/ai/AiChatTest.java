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
    @SuppressWarnings("unchecked")
    private final CachedSetting<String> first = mock(CachedSetting.class);
    @SuppressWarnings("unchecked")
    private final CachedSetting<String> second = mock(CachedSetting.class);
    private final AiChat ai = new AiChat(first, second, alerts, List.of(openAi, deepSeek));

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
            when(service.ask(any(), any(), anyInt())).thenReturn(answer);
        }
    }

    private void choose(String one, String other) {
        when(first.get()).thenReturn(one);
        when(second.get()).thenReturn(other);
    }

    private String answeredBy(String one, String other) {
        choose(one, other);
        return ai.ask("규칙", "질문", 100).path("by").asString();
    }

    @Test
    void onlyTheFirstIsAskedWhileItAnswers() {
        assertThat(answeredBy("openai", "deepseek")).isEqualTo("openai");
        assertThat(answeredBy("deepseek", "openai")).isEqualTo("deepseek");
        assertThat(answeredBy("deepseek", "none")).isEqualTo("deepseek");
        verify(openAi, times(1)).ask(any(), any(), anyInt());
    }

    @Test
    void theOtherStandsInOnlyWhereItIsAllowed() {
        when(openAi.ask(any(), any(), anyInt())).thenThrow(new AiChat.Unavailable("HTTP 503"));
        assertThat(answeredBy("openai", "deepseek")).isEqualTo("deepseek");
        assertThatThrownBy(() -> answeredBy("openai", "none")).isInstanceOf(AiChat.Unavailable.class);
        verify(alerts, never()).raise(any(), any(), any(), any());
    }

    @Test
    void aRefusalIsReportedEvenWhenTheOtherAnswered() {
        when(openAi.ask(any(), any(), anyInt())).thenThrow(new AiChat.Refused(401));
        assertThat(answeredBy("openai", "deepseek")).isEqualTo("deepseek");
        verify(alerts).raise(eq(AiChat.ALERT), eq("openai"), any(), contains("KEY_OF_openai"));
        assertThatThrownBy(() -> answeredBy("openai", "none")).isInstanceOf(AiChat.Refused.class);
    }

    @Test
    void itIsAskedAgainLaterWhenOneOfThemWasOnlyBusy() {
        when(openAi.ask(any(), any(), anyInt())).thenThrow(new AiChat.Refused(402));
        when(deepSeek.ask(any(), any(), anyInt())).thenThrow(new AiChat.Unavailable("HTTP 429"));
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
}
