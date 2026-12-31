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
import java.util.function.UnaryOperator;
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
        protected Unavailable(String reason) {
            super(reason);
        }
    }

    /** Every AI refuses the site itself (key, balance, model name): asking again changes nothing until someone acts. */
    public static class Refused extends RuntimeException {
        private final int status;

        Refused(int status) {
            super("HTTP " + status);
            this.status = status;
        }

        /** What was sent may be the reason (400, 413, 415, 422), rather than the key or the balance. */
        boolean aboutTheQuestion() {
            return status == 400 || status == 413 || status == 415 || status == 422;
        }
    }

    public static final String FIRST_KEY = "ai.first";
    public static final String SECOND_KEY = "ai.second";
    static final String ALERT = "AI_REFUSED";
    private static final String NONE = "none";
    static final Choice OPENAI = new Choice("openai", "OpenAI");
    static final Choice DEEPSEEK = new Choice("deepseek", "DeepSeek");
    static final Choice CLAUDE = new Choice("claude", "Claude");
    private static final List<Choice> ALL = List.of(OPENAI, DEEPSEEK, CLAUDE);
    private static final SiteSettingDefinition FIRST = SiteSettingDefinition.choice(FIRST_KEY, OPENAI.value(),
            "먼저 쓸 AI (AI 링크 요약, AI 광고 글 찾기, AI 답 보기에 씀. 키는 서버 .env에 두고, 키가 없는 AI는 건너뜀)", ALL);
    private static final SiteSettingDefinition SECOND = SiteSettingDefinition.choice(SECOND_KEY, DEEPSEEK.value(),
            "안 될 때 대신 쓸 AI (먼저 쓸 AI가 답하지 않거나 거절할 때. 하나만 쓰려면 \"쓰지 않음\")",
            List.of(new Choice(NONE, "쓰지 않음"), OPENAI, DEEPSEEK, CLAUDE));

    private final List<AiService> services;
    private final CachedSetting<String> first;
    private final CachedSetting<String> second;
    private final AdminAlerts alerts;
    private final AiUsage usage;

    @Autowired
    public AiChat(SettingCache settings, AdminAlerts alerts, AiUsage usage,
                  @Value("${javaboard.ai.openai.url:https://api.openai.com/v1}") String openAiUrl,
                  @Value("${javaboard.ai.openai.model:gpt-6-luna}") String openAiModel,
                  @Value("${javaboard.ai.openai.api-key:}") String openAiKey,
                  @Value("${javaboard.ai.deepseek.url:https://api.deepseek.com}") String deepSeekUrl,
                  @Value("${javaboard.ai.deepseek.model:deepseek-flash}") String deepSeekModel,
                  @Value("${javaboard.ai.deepseek.api-key:}") String deepSeekKey,
                  @Value("${javaboard.ai.claude.url:https://api.anthropic.com/v1}") String claudeUrl,
                  @Value("${javaboard.ai.claude.model:claude-haiku-5-5}") String claudeModel,
                  @Value("${javaboard.ai.claude.api-key:}") String claudeKey) {
        this(settings.text(FIRST), settings.text(SECOND), alerts, usage, List.of(
                new AiService(OPENAI.value(), OPENAI.label(), openAiUrl, openAiModel, openAiKey),
                new AiService(DEEPSEEK.value(), DEEPSEEK.label(), deepSeekUrl, deepSeekModel, deepSeekKey),
                new AiService(CLAUDE.value(), CLAUDE.label(), claudeUrl, claudeModel, claudeKey)));
    }

    AiChat(CachedSetting<String> first, CachedSetting<String> second, AdminAlerts alerts, AiUsage usage,
           List<AiService> services) {
        this.first = first;
        this.second = second;
        this.alerts = alerts;
        this.usage = usage;
        this.services = services;
    }

    @Override
    public String settingGroup() {
        return SettingGroups.AI;
    }

    @Override
    public String settingsPage() {
        return "/admin/ai";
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
     * @param rules     what each AI is told, by its id: they need different words
     * @param maxTokens the longest answer paid for
     */
    public JsonNode ask(UnaryOperator<String> rules, String question, int maxTokens) {
        return ask(rules, question, List.of(), maxTokens);
    }

    /** {@link #ask(UnaryOperator, String, int)} with pictures; an AI that does not take them is asked without. */
    public JsonNode ask(UnaryOperator<String> rules, String question, List<AiImage> images, int maxTokens) {
        RuntimeException failure = new Unavailable("no AI is set");
        boolean busy = false;
        for (var service : chosen()) {
            try {
                return withOrWithout(service, rules.apply(service.id()), question, images, maxTokens).json();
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

    /**
     * One AI's answer, chosen or not, for an administrator trying it out: no other stands in and nobody is alerted.
     *
     * @throws Unavailable also when it has no key
     */
    public AiAnswer askOne(String id, String rules, String question, int maxTokens) {
        var service = named(id).filter(AiService::configured).findFirst()
                .orElseThrow(() -> new Unavailable("no key"));
        return counted(service, rules, question, List.of(), maxTokens);
    }

    private AiAnswer withOrWithout(AiService service, String rules, String question, List<AiImage> images, int maxTokens) {
        try {
            return counted(service, rules, question, images, maxTokens);
        } catch (Refused e) {
            if (images.isEmpty() || !e.aboutTheQuestion()) {
                throw e;
            }
            return counted(service, rules, question, List.of(), maxTokens);
        }
    }

    private AiAnswer counted(AiService service, String rules, String question, List<AiImage> images, int maxTokens) {
        try {
            var answer = service.ask(rules, question, images, maxTokens);
            usage.answered(service.id(), answer);
            return answer;
        } catch (Unavailable | Refused e) {
            usage.failed(service.id());
            throw e;
        }
    }

    /** An AI the site knows, for the admin screens; its key is never shown. */
    public record Known(String id, String name, String model, boolean hasKey, String keyName) {
    }

    public List<Known> known() {
        return services.stream().map(service -> new Known(service.id(), service.name(), service.model(), service.configured(),
                service.keyName())).toList();
    }

    /** The name of the AI {@code id}. */
    public static String nameOf(String id) {
        return ALL.stream().filter(ai -> ai.value().equals(id)).map(Choice::label).findFirst().orElse(id);
    }

    /** The id of the AI that is asked first now, one without a key passed over; empty when none can be asked. */
    public Optional<String> usedFirst() {
        return chosen().stream().findFirst().map(AiService::id);
    }

    String first() {
        return first.get();
    }

    String second() {
        return second.get();
    }

    static List<Choice> firstChoices() {
        return FIRST.choices();
    }

    static List<Choice> secondChoices() {
        return SECOND.choices();
    }

    private List<AiService> chosen() {
        return Stream.of(first.get(), second.get()).distinct().flatMap(this::named).filter(AiService::configured).toList();
    }

    private Stream<AiService> named(String id) {
        return services.stream().filter(service -> service.id().equals(id));
    }
}
