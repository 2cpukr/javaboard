package com.javaboard.service.ai;

import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * What each AI costs for a million tokens, in dollars, as an administrator wrote it down (settings
 * {@code ai.price.<AI>.input|output}): only for the estimate on the statistics screen, since the AIs do not say what a
 * call cost. The defaults are the prices of 2026-12-29 (DeepSeek's of its busy hours, twice the others).
 */
@Component
public class AiPrices implements SiteSettingDefinitions {

    static final String INVALID = "단가는 0~1000 사이의 숫자로, 소수 넷째 자리까지 입력하세요.";
    private static final BigDecimal MAX = BigDecimal.valueOf(1000);

    /** Dollars for a million tokens read and written. */
    public record Price(BigDecimal input, BigDecimal output) {
    }

    private record Kept(SiteSettingDefinition inputDefinition, CachedSetting<String> input,
                        SiteSettingDefinition outputDefinition, CachedSetting<String> output) {
    }

    private final Map<String, Kept> prices = new LinkedHashMap<>();

    public AiPrices(SettingCache settings) {
        add(settings, AiChat.OPENAI.value(), "0.1", "0.5");
        add(settings, AiChat.DEEPSEEK.value(), "0.3", "1.2");
        add(settings, AiChat.CLAUDE.value(), "0.1", "0.5");
    }

    private void add(SettingCache settings, String ai, String input, String output) {
        var name = AiChat.nameOf(ai);
        var in = price(inputKey(ai), input, name + " 단가: 입력 100만 토큰(달러)");
        var out = price(outputKey(ai), output, name + " 단가: 출력 100만 토큰(달러)");
        prices.put(ai, new Kept(in, settings.of(in.key(), AiPrices::normalize, input), out,
                settings.of(out.key(), AiPrices::normalize, output)));
    }

    private static SiteSettingDefinition price(String key, String defaultValue, String description) {
        return new SiteSettingDefinition(key, "STRING", defaultValue, description + ". 사용 통계의 비용을 어림하는 데만 씀",
                AiPrices::normalize, INVALID);
    }

    static String inputKey(String ai) {
        return "ai.price." + ai + ".input";
    }

    static String outputKey(String ai) {
        return "ai.price." + ai + ".output";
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
        return prices.values().stream().flatMap(kept -> Stream.of(kept.inputDefinition(), kept.outputDefinition())).toList();
    }

    static Optional<String> normalize(String value) {
        var text = value == null ? "" : value.strip();
        if (!text.matches("\\d{1,4}(\\.\\d{1,4})?")) {
            return Optional.empty();
        }
        var price = new BigDecimal(text);
        return price.compareTo(MAX) > 0 ? Optional.empty()
                : Optional.of(price.signum() == 0 ? "0" : price.stripTrailingZeros().toPlainString());
    }

    public Price of(String ai) {
        var kept = prices.get(ai);
        return new Price(new BigDecimal(kept.input().get()), new BigDecimal(kept.output().get()));
    }

    /** What a call cost, in millionths of a dollar: tokens times dollars for a million of them. */
    long micros(String ai, long inputTokens, long outputTokens) {
        var price = of(ai);
        return price.input().multiply(BigDecimal.valueOf(inputTokens))
                .add(price.output().multiply(BigDecimal.valueOf(outputTokens))).setScale(0, RoundingMode.HALF_UP).longValue();
    }
}
