package com.javaboard.service.ai;

import tools.jackson.databind.JsonNode;

/**
 * What an AI answered.
 *
 * @param json         a JSON object, empty when it wrote something else
 * @param inputTokens  what it read, by its own count; 0 when it does not say
 * @param outputTokens what it wrote
 * @param stopped      why it did not finish; {@code null} when it did
 */
public record AiAnswer(JsonNode json, long inputTokens, long outputTokens, String stopped) {
}
