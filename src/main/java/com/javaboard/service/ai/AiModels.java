package com.javaboard.service.ai;

import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinition.Choice;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The AI models an administrator may choose from, each with what it costs (setting {@value #KEY}, one a line; user decision
 * 2027-01-01): a new one is added and tried without starting the site again. The list starts with one of each company, as the
 * environment names it. Which is asked for what is an {@link AiModelChoice}. The prices are only for the estimates, since
 * the AIs do not say what a call cost; the first ones are of 2026-12-29 (DeepSeek's of its busy hours, twice the others).
 */
@Component
public class AiModels implements SiteSettingDefinitions {

    static final String KEY = "ai.models";
    /** A try asks all of them, and every one is paid for. */
    static final int MAX = 10;
    static final String INVALID_NAME = "모델 이름은 그 AI의 문서에 적힌 그대로, 띄어쓰기 없이 80자까지 입력하세요.";
    static final String INVALID_PRICE = "단가는 0~1000 사이의 숫자로, 소수 넷째 자리까지 입력하세요.";
    private static final BigDecimal MAX_PRICE = BigDecimal.valueOf(1000);

    /**
     * @param ai     the company's id
     * @param name   what the company calls it
     * @param input  dollars for a million tokens read
     * @param output dollars for a million written
     */
    public record Model(String ai, String name, BigDecimal input, BigDecimal output) {

        /** What the settings and the screens know it by. */
        public String id() {
            return ai + "/" + name;
        }

        public String label() {
            return AiServices.nameOf(ai) + " " + name;
        }

        /** What a call cost, in millionths of a dollar: tokens times dollars for a million of them. */
        long micros(long inputTokens, long outputTokens) {
            return input.multiply(BigDecimal.valueOf(inputTokens)).add(output.multiply(BigDecimal.valueOf(outputTokens)))
                    .setScale(0, RoundingMode.HALF_UP).longValue();
        }

        private String line() {
            return id() + " " + input.toPlainString() + " " + output.toPlainString();
        }
    }

    private final AiServices services;
    private final List<Model> starting;
    private final SiteSettingDefinition definition;
    private final CachedSetting<List<Model>> models;
    private final List<AiModelChoice> choices = new CopyOnWriteArrayList<>();

    AiModels(SettingCache settings, AiServices services, @Value("${javaboard.ai.openai.model:}") String openAi,
             @Value("${javaboard.ai.deepseek.model:}") String deepSeek, @Value("${javaboard.ai.claude.model:}") String claude) {
        this.services = services;
        this.starting = List.of(starting("openai", openAi, "gpt-6-luna", "0.1", "0.5"),
                starting("deepseek", deepSeek, "deepseek-flash", "0.3", "1.2"), starting("claude", claude, "claude-haiku-5-5", "0.1", "0.5"));
        this.definition = new SiteSettingDefinition(KEY, "STRING", text(starting), "AI 모델과 단가 (한 줄에 하나: AI/모델 이름, "
                + "입력과 출력 100만 토큰의 달러. 여기 있는 것 가운데 쓸 것을 고름. 단가는 비용을 어림하는 데만 씀)",
                value -> parse(value).map(AiModels::text), "모델 목록이 올바르지 않습니다. AI 설정 화면에서 고치세요.");
        this.models = settings.of(KEY, AiModels::parse, starting);
    }

    private static Model starting(String ai, String name, String usual, String input, String output) {
        return new Model(ai, name(name).orElse(usual), new BigDecimal(input), new BigDecimal(output));
    }

    /** {@code name} as a model's name; empty when it cannot be one. */
    static Optional<String> name(String name) {
        return Optional.ofNullable(name).map(String::strip).filter(text -> text.matches("[!-~]{1,80}"));
    }

    /** {@code price} as dollars; empty when it is not a price. */
    static Optional<BigDecimal> price(String price) {
        return Optional.ofNullable(price).map(String::strip).filter(text -> text.matches("\\d{1,4}(\\.\\d{1,4})?"))
                .map(BigDecimal::new).filter(dollars -> dollars.compareTo(MAX_PRICE) <= 0)
                .map(dollars -> dollars.signum() == 0 ? BigDecimal.ZERO : new BigDecimal(dollars.stripTrailingZeros().toPlainString()));
    }

    static String text(List<Model> models) {
        return models.stream().map(Model::line).collect(Collectors.joining("\n"));
    }

    private static Optional<List<Model>> parse(String value) {
        var found = new ArrayList<Model>();
        for (var line : value == null ? new String[0] : value.strip().split("\\s*\\n\\s*")) {
            var parts = line.split(" +");
            var id = parts[0].split("/", 2);
            if (parts.length != 3 || id.length != 2 || AiServices.nameOf(id[0]).equals(id[0]) || name(id[1]).isEmpty()
                    || price(parts[1]).isEmpty() || price(parts[2]).isEmpty()) {
                return Optional.empty();
            }
            found.add(new Model(id[0], id[1], price(parts[1]).get(), price(parts[2]).get()));
        }
        return found.isEmpty() || found.size() > MAX || found.stream().map(Model::id).distinct().count() < found.size()
                ? Optional.empty() : Optional.of(List.copyOf(found));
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
        return List.of(definition);
    }

    public List<Model> all() {
        return models.get();
    }

    /** The model {@code id}; for a company's id alone (what was stored before there were models to choose from) its first one. */
    Optional<Model> find(String id) {
        var all = all();
        return all.stream().filter(model -> model.id().equals(id)).findFirst()
                .or(() -> all.stream().filter(model -> model.ai().equals(id)).findFirst());
    }

    /** The models as the values of a setting; one that cannot be asked says so. */
    List<Choice> offered() {
        return all().stream().map(model -> new Choice(model.id(), model.label() + (services.hasKey(model.ai()) ? "" : " (키 없음)"))).toList();
    }

    /**
     * A setting that names one of the models.
     *
     * @param key   its key
     * @param first the company whose model it is at first; {@code null} for {@code other}
     * @param other what may be chosen instead of a model, and is taken when the chosen one is gone; {@code null} for nothing
     */
    AiModelChoice choice(SettingCache settings, String key, String first, Choice other, String description) {
        Supplier<List<Choice>> offers = () -> Stream.concat(Stream.ofNullable(other), offered().stream()).toList();
        var starts = starting.stream().filter(model -> model.ai().equals(first)).map(Model::id).findFirst().orElseGet(() -> other.value());
        var choice = new AiModelChoice(this, SiteSettingDefinition.choiceOf(key, starts, description, offers, "목록에 있는 모델을 고르세요."),
                settings, other == null ? null : other.value());
        choices.add(choice);
        return choice;
    }

    /** What a feature asks: the same as the site at first, or a model of its own. */
    public AiModelChoice ofFeature(SettingCache settings, String key, String feature) {
        return choice(settings, key, null, new Choice(AiModelChoice.SAME, "먼저 쓸 모델과 같음"),
                feature + ": 쓸 AI 모델 (답하지 않으면 AI 설정의 안 될 때 대신 쓸 모델이 답함)");
    }

    /** Whether anything asks the model {@code id}. */
    boolean used(String id) {
        return choices.stream().anyMatch(choice -> choice.get().equals(id));
    }
}
