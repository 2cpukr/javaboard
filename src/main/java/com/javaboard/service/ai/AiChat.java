package com.javaboard.service.ai;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingChangeWarning;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinition.Choice;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.system.AdminAlerts;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

/**
 * Asks an AI one question and gets JSON back. An administrator says which of the {@link AiModels} is asked
 * ({@value #FIRST_KEY}, unless the feature that asks was given its own, {@link AiModelChoice}) and which one, if any, stands
 * in when it does not answer ({@value #SECOND_KEY}, user decision 2026-12-29). One whose company has no key is passed over.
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

        int status() {
            return status;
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

    private final AiModels models;
    private final AiServices services;
    private final AiModelChoice first;
    private final AiModelChoice second;
    private final AdminAlerts alerts;
    private final AiUsage usage;

    public AiChat(SettingCache settings, AiModels models, AiServices services, AdminAlerts alerts, AiUsage usage) {
        this.models = models;
        this.services = services;
        this.alerts = alerts;
        this.usage = usage;
        this.first = models.choice(settings, FIRST_KEY, "openai", null,
                "먼저 쓸 AI 모델 (AI 링크 요약, AI 광고 글 찾기, AI 답 보기에 씀. 그 화면에서 다른 모델을 고르면 그것을 씀. 키는 서버 .env에 두고, 키가 없는 모델은 건너뜀)");
        this.second = models.choice(settings, SECOND_KEY, "deepseek", new Choice(NONE, "쓰지 않음"),
                "안 될 때 대신 쓸 AI 모델 (쓰는 모델이 답하지 않거나 거절할 때. 하나만 쓰려면 \"쓰지 않음\")");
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
        return List.of(first.definition(), second.definition());
    }

    /** The company of the model just chosen has no key. */
    @Override
    public Optional<String> warning(String key, String value) {
        return !FIRST_KEY.equals(key) && !SECOND_KEY.equals(key) ? Optional.empty()
                : models.find(value).flatMap(model -> services.of(model.ai())).filter(service -> !service.configured())
                .map(service -> "서버 .env에 " + service.keyName() + "가 없어서 이 모델은 쓰지 않습니다. 키를 넣고 다시 시작하세요.");
    }

    /** Whether a model that may be asked for {@code use} has its key. */
    public boolean configured(AiModelChoice use) {
        return !chosen(use).isEmpty();
    }

    /**
     * The AI's answer as a JSON object; an empty object when it wrote something else. {@code rules} must ask for JSON.
     * An AI that refuses the site is reported to the administrators even when the other answered.
     *
     * @param use       which model the feature that asks was given
     * @param rules     what each AI is told, by its company's id: they need different words
     * @param maxTokens the longest answer paid for
     */
    public JsonNode ask(AiModelChoice use, UnaryOperator<String> rules, String question, int maxTokens) {
        return ask(use, rules, question, List.of(), maxTokens);
    }

    /** {@link #ask(AiModelChoice, UnaryOperator, String, int)} with pictures; a model that does not take them is asked without. */
    public JsonNode ask(AiModelChoice use, UnaryOperator<String> rules, String question, List<AiImage> images, int maxTokens) {
        RuntimeException failure = new Unavailable("no AI is set");
        boolean busy = false;
        for (var model : chosen(use)) {
            try {
                return withOrWithout(model, rules.apply(model.ai()), question, images, maxTokens).json();
            } catch (Unavailable e) {
                busy = true;
                failure = e;
            } catch (Refused e) {
                alerts.raise(ALERT, model.id(), model.label() + "가 요청을 거부함", "AI 서비스가 요청을 거부했습니다("
                        + e.getMessage() + "). 관리자 > AI 설정의 모델 이름, .env의 " + services.of(model.ai()).orElseThrow().keyName()
                        + ", 그 서비스의 남은 금액을 확인하세요.");
                failure = busy ? failure : e;
            }
        }
        throw failure;
    }

    /**
     * One model's answer, chosen or not, for an administrator trying it out: no other stands in and nobody is alerted.
     *
     * @throws Unavailable also when it has no key
     */
    public AiAnswer askOne(AiModels.Model model, String rules, String question, int maxTokens) {
        return askOne(model, rules, question, List.of(), maxTokens);
    }

    private AiAnswer withOrWithout(AiModels.Model model, String rules, String question, List<AiImage> images, int maxTokens) {
        try {
            return askOne(model, rules, question, images, maxTokens);
        } catch (Refused e) {
            if (images.isEmpty() || !e.aboutTheQuestion()) {
                throw e;
            }
            return askOne(model, rules, question, List.of(), maxTokens);
        }
    }

    private AiAnswer askOne(AiModels.Model model, String rules, String question, List<AiImage> images, int maxTokens) {
        var service = services.of(model.ai()).filter(AiService::configured).orElseThrow(() -> new Unavailable("no key"));
        try {
            var answer = service.ask(model.name(), rules, question, images, maxTokens);
            usage.answered(model, answer);
            return answer;
        } catch (Unavailable | Refused e) {
            usage.failed(service.id());
            throw e;
        }
    }

    /** An AI company the site knows, for the admin screens; its key is never shown. */
    public record Known(String id, String name, boolean hasKey, String keyName) {
    }

    public List<Known> known() {
        return services.all().stream().map(service -> new Known(service.id(), service.name(), service.configured(), service.keyName())).toList();
    }

    /** The models that can be asked: those whose company has a key. */
    public List<AiModels.Model> ready() {
        return models.all().stream().filter(model -> services.hasKey(model.ai())).toList();
    }

    /** The model asked first for {@code use} now, one without a key passed over; empty when none can be asked. */
    public Optional<AiModels.Model> usedFirst(AiModelChoice use) {
        return chosen(use).stream().findFirst();
    }

    AiModelChoice first() {
        return first;
    }

    AiModelChoice second() {
        return second;
    }

    private List<AiModels.Model> chosen(AiModelChoice use) {
        var wanted = use.get();
        return Stream.of(AiModelChoice.SAME.equals(wanted) ? first.get() : wanted, second.get()).distinct()
                .flatMap(id -> models.find(id).stream()).filter(model -> services.hasKey(model.ai())).toList();
    }
}
