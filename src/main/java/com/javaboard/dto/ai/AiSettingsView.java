package com.javaboard.dto.ai;

import com.javaboard.service.settings.SiteSettingDefinition.Choice;

import java.util.List;

/** The admin screen AI 설정: which AI is asked, and each AI's model, whether it has a key, and its price. */
public record AiSettingsView(String first, List<Choice> firstChoices, String second, List<Choice> secondChoices, List<Ai> services) {

    /** @param keyName the environment variable its key is read from; the key itself is never shown */
    public record Ai(String id, String name, String model, boolean hasKey, String keyName, String inputPrice, String outputPrice) {
    }
}
