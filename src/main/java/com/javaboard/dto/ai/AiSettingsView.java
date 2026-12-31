package com.javaboard.dto.ai;

import com.javaboard.service.settings.SiteSettingDefinition.Choice;

import java.util.List;

/** The admin screen AI 설정: which model is asked, the models to choose from with their prices, and the companies they are of. */
public record AiSettingsView(String first, List<Choice> firstChoices, String second, List<Choice> secondChoices, List<Model> models, List<Ai> services) {

    /**
     * @param keyName the environment variable its company's key is read from; the key itself is never shown
     * @param used    something asks it, so it stays on the list
     */
    public record Model(String id, String ai, String name, boolean hasKey, String keyName, String inputPrice, String outputPrice, boolean used) {
    }

    public record Ai(String id, String name, boolean hasKey) {
    }
}
