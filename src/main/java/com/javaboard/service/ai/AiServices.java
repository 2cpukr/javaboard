package com.javaboard.service.ai;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * The AI companies the site can ask: OpenAI, DeepSeek and Claude. Their keys and addresses come from the environment, never
 * the database: whoever could change the address on an admin screen would be sent the key. Which of their models are asked:
 * {@link AiModels}.
 */
@Component
class AiServices {

    private final List<AiService> all;

    @Autowired
    AiServices(@Value("${javaboard.ai.openai.url:https://api.openai.com/v1}") String openAiUrl,
               @Value("${javaboard.ai.openai.api-key:}") String openAiKey,
               @Value("${javaboard.ai.deepseek.url:https://api.deepseek.com}") String deepSeekUrl,
               @Value("${javaboard.ai.deepseek.api-key:}") String deepSeekKey,
               @Value("${javaboard.ai.claude.url:https://api.anthropic.com/v1}") String claudeUrl,
               @Value("${javaboard.ai.claude.api-key:}") String claudeKey) {
        this(List.of(new AiService("openai", nameOf("openai"), openAiUrl, openAiKey),
                new AiService("deepseek", nameOf("deepseek"), deepSeekUrl, deepSeekKey),
                new AiService("claude", nameOf("claude"), claudeUrl, claudeKey)));
    }

    AiServices(List<AiService> all) {
        this.all = List.copyOf(all);
    }

    List<AiService> all() {
        return all;
    }

    Optional<AiService> of(String id) {
        return all.stream().filter(service -> service.id().equals(id)).findFirst();
    }

    boolean hasKey(String id) {
        return of(id).filter(AiService::configured).isPresent();
    }

    /** The name of the company {@code id}. */
    static String nameOf(String id) {
        return switch (id) {
            case "openai" -> "OpenAI";
            case "deepseek" -> "DeepSeek";
            case "claude" -> "Claude";
            default -> id;
        };
    }
}
