package com.javaboard.service.ai;

import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingChangeWarning;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinition.Choice;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.system.AdminAlerts;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Asks an AI one question and gets JSON back. The site knows OpenAI, DeepSeek and Claude, and an administrator says
 * which is asked ({@value #FIRST_KEY}) and which one, if any, stands in when it does not answer ({@value #SECOND_KEY},
 * user decision 2026-12-29). An AI without a key is passed over. Keys, addresses and models come from the
 * environment, never the database: whoever could change the address on an admin screen would be sent the key.
 * Uses no database for the question itself: call it outside a transaction.
 */
@Component
public class AiChat implements SiteSettingDefinitions, SiteSettingChangeWarning {

    /** No AI can answer now (busy, down, not reached): the same question may be asked again later. */
    public static class Unavailable extends RuntimeException {
        Unavailable(String reason) {
            super(reason);
        }
    }

    /** Every AI refuses the site itself (key, balance, model name): asking again changes nothing until someone acts. */
    public static class Refused extends RuntimeException {
        Refused(int status) {
            super("HTTP " + status);
        }
    }

    public static final String FIRST_KEY = "ai.first";
    public static final String SECOND_KEY = "ai.second";
    static final String ALERT = "AI_REFUSED";
    private static final String NONE = "none";
    private static final Choice OPENAI = new Choice("openai", "OpenAI");
    private static final Choice DEEPSEEK = new Choice("deepseek", "DeepSeek");
    private static final Choice CLAUDE = new Choice("claude", "Claude");
    private static final SiteSettingDefinition FIRST = SiteSettingDefinition.choice(FIRST_KEY, OPENAI.value(),
            "먼저 쓸 AI (링크 AI 요약에 씀. 키는 서버 .env에 두고, 키가 없는 AI는 건너뜀)", List.of(OPENAI, DEEPSEEK, CLAUDE));
    private static final SiteSettingDefinition SECOND = SiteSettingDefinition.choice(SECOND_KEY, DEEPSEEK.value(),
            "안 될 때 대신 쓸 AI (먼저 쓸 AI가 답하지 않거나 거절할 때. 하나만 쓰려면 \"쓰지 않음\")",
            List.of(new Choice(NONE, "쓰지 않음"), OPENAI, DEEPSEEK, CLAUDE));

    private final List<AiService> services;
    private final CachedSetting<String> first;
    private final CachedSetting<String> second;
    private final AdminAlerts alerts;

    @Autowired
    public AiChat(SettingCache settings, AdminAlerts alerts,
                  @Value("${javaboard.ai.openai.url:https://api.openai.com/v1}") String openAiUrl,
                  @Value("${javaboard.ai.openai.model:gpt-6-luna}") String openAiModel,
                  @Value("${javaboard.ai.openai.api-key:}") String openAiKey,
                  @Value("${javaboard.ai.deepseek.url:https://api.deepseek.com}") String deepSeekUrl,
                  @Value("${javaboard.ai.deepseek.model:deepseek-flash}") String deepSeekModel,
                  @Value("${javaboard.ai.deepseek.api-key:}") String deepSeekKey,
                  @Value("${javaboard.ai.claude.url:https://api.anthropic.com/v1}") String claudeUrl,
                  @Value("${javaboard.ai.claude.model:claude-haiku-5-5}") String claudeModel,
                  @Value("${javaboard.ai.claude.api-key:}") String claudeKey) {
        this(settings.text(FIRST), settings.text(SECOND), alerts, List.of(
                new AiService(OPENAI.value(), OPENAI.label(), openAiUrl, openAiModel, openAiKey),
                new AiService(DEEPSEEK.value(), DEEPSEEK.label(), deepSeekUrl, deepSeekModel, deepSeekKey),
                new AiService(CLAUDE.value(), CLAUDE.label(), claudeUrl, claudeModel, claudeKey)));
    }

    AiChat(CachedSetting<String> first, CachedSetting<String> second, AdminAlerts alerts, List<AiService> services) {
        this.first = first;
        this.second = second;
        this.alerts = alerts;
        this.services = services;
    }

    @Override
    public String settingGroup() {
        return SettingGroups.BOARD;
    }

    @Override
    public boolean superAdminOnly(String key) {
        return true;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(FIRST, SECOND);
    }

    /** The AI just chosen has no key. */
    @Override
    public Optional<String> warning(String key, String value) {
        return !FIRST_KEY.equals(key) && !SECOND_KEY.equals(key) ? Optional.empty()
                : named(value).filter(service -> !service.configured()).findFirst().map(service -> "서버 .env에 "
                        + service.keyName() + "가 없어서 이 AI는 쓰지 않습니다. 키를 넣고 다시 시작하세요.");
    }

    /** Whether an AI the administrator chose has its key. */
    public boolean configured() {
        return !chosen().isEmpty();
    }

    /**
     * The AI's answer as a JSON object; an empty object when it wrote something else. {@code rules} must ask for JSON.
     * An AI that refuses the site is reported to the administrators even when the other answered.
     *
     * @param maxTokens the longest answer paid for
     */
    public JsonNode ask(String rules, String question, int maxTokens) {
        RuntimeException failure = new Unavailable("no AI is set");
        boolean busy = false;
        for (var service : chosen()) {
            try {
                return service.ask(rules, question, maxTokens);
            } catch (Unavailable e) {
                busy = true;
                failure = e;
            } catch (Refused e) {
                alerts.raise(ALERT, service.id(), service.name() + "가 요청을 거부함", "AI 서비스가 요청을 거부했습니다("
                        + e.getMessage() + "). .env의 " + service.keyName() + "와 모델 이름, 그 서비스의 남은 금액을 확인하세요.");
                failure = busy ? failure : e;
            }
        }
        throw failure;
    }

    private List<AiService> chosen() {
        return Stream.of(first.get(), second.get()).distinct().flatMap(this::named).filter(AiService::configured).toList();
    }

    private Stream<AiService> named(String id) {
        return services.stream().filter(service -> service.id().equals(id));
    }
}
