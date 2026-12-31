package com.javaboard.service.ai;

import com.javaboard.dto.ai.AiPromptView;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingChanges;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.http.HttpStatus;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * What the AIs are told for one job: a prompt for each since they follow different words (user decision 2026-12-29),
 * which administrators change and try on that job's screen. What must never go missing, the form of the answer and that
 * orders in a stranger's text are not followed, is the job's own fixed part and not theirs to change. A job is a bean
 * that extends this.
 */
public abstract class AiPrompts implements SiteSettingDefinitions {

    public static final int MAX = 2000;
    public static final String INVALID = "프롬프트는 1~" + MAX + "자로 입력하세요.";

    private final String page;
    private final String fixed;
    private final Map<String, SiteSettingDefinition> definitions = new LinkedHashMap<>();
    private final Map<String, CachedSetting<String>> prompts = new LinkedHashMap<>();

    /**
     * @param key    the start of the settings' keys, before the AI's id
     * @param page   the admin screen where the prompts are changed
     * @param about  what the prompts are for, with {@code %s} for the AI's name
     * @param fixed  what every AI is told before its prompt
     * @param firsts the prompt each AI starts with, by its id
     */
    protected AiPrompts(SettingCache settings, String key, String page, String about, String fixed, Map<String, String> firsts) {
        this.page = page;
        this.fixed = fixed;
        firsts.forEach((ai, first) -> {
            var definition = new SiteSettingDefinition(key + ai, "STRING", first, about.formatted(AiServices.nameOf(ai)),
                    AiPrompts::normalize, INVALID);
            definitions.put(ai, definition);
            prompts.put(ai, settings.text(definition));
        });
    }

    static Optional<String> normalize(String value) {
        var text = value == null ? "" : value.replace("\r\n", "\n").strip();
        return text.isEmpty() || text.length() > MAX ? Optional.empty() : Optional.of(text);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.AI;
    }

    @Override
    public String settingsPage() {
        return page;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.copyOf(definitions.values());
    }

    /** All an AI is told. */
    public String rules(String ai) {
        return rulesWith(prompts.get(ai).get());
    }

    /** Each AI's prompt as it is saved, by the AI's id. */
    public Map<String, String> saved() {
        var saved = new LinkedHashMap<String, String>();
        prompts.forEach((ai, prompt) -> saved.put(ai, prompt.get()));
        return saved;
    }

    /** The same with a prompt that is only being tried. */
    String rulesWith(String prompt) {
        return fixed + prompt;
    }

    /** Each AI with its prompt, for the job's screen; the one asked for {@code use} now is open, or else one that has a key. */
    public List<AiPromptView> views(AiChat ai, AiModelChoice use) {
        var open = ai.usedFirst(use).map(AiModels.Model::ai).or(() -> ai.known().stream().filter(AiChat.Known::hasKey).map(AiChat.Known::id).findFirst()).orElse(null);
        return ai.known().stream().map(known -> new AiPromptView(known.id(), known.name(), known.hasKey(), known.id().equals(open),
                prompts.get(known.id()).get(), definitions.get(known.id()).defaultValue())).toList();
    }

    /** Saves one AI's prompt in the caller's transaction. */
    public void update(SettingChanges changes, String ai, String prompt) {
        update(changes, "prompt", ai, prompt);
    }

    /** The same on a screen with more than one prompt for an AI; {@code field} is the box a refusal is about. */
    public void update(SettingChanges changes, String field, String ai, String prompt) {
        if (!prompts.containsKey(ai)) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "그런 AI가 없습니다.");
        }
        changes.saveIfChanged(definitions.get(ai).key(), prompts.get(ai).get(), normalize(prompt)
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, field, INVALID)));
    }
}
