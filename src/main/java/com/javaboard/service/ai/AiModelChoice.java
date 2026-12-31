package com.javaboard.service.ai;

import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinition.Choice;

import java.util.List;

/** Which of the {@link AiModels} is asked for something, as a setting: made by {@link AiModels#ofFeature} for a feature. */
public final class AiModelChoice {

    /** A feature asks what the site asks first. */
    static final String SAME = "same";

    private final AiModels models;
    private final SiteSettingDefinition definition;
    private final CachedSetting<String> chosen;
    private final String other;

    AiModelChoice(AiModels models, SiteSettingDefinition definition, SettingCache settings, String other) {
        this.models = models;
        this.definition = definition;
        this.chosen = settings.text(definition);
        this.other = other;
    }

    public String key() {
        return definition.key();
    }

    public SiteSettingDefinition definition() {
        return definition;
    }

    /** The values it may have now. */
    public List<Choice> choices() {
        return definition.choices();
    }

    /** The id of the model chosen, or what is chosen instead of one; so too when the model is gone from the list. */
    public String get() {
        var value = chosen.get();
        return value.equals(other) ? value : models.find(value).map(AiModels.Model::id)
                .orElseGet(() -> other != null ? other : models.all().getFirst().id());
    }
}
