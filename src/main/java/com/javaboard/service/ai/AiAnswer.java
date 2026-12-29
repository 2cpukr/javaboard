package com.javaboard.service.ai;

import tools.jackson.databind.JsonNode;

/**
 * What an AI answered.
 *
 * @param json         a JSON object, empty when it wrote something else
 * @param inputTokens  what it read, by its own count; 0 when it does not say
 * @param outputTokens what it wrote
 */
public record AiAnswer(JsonNode json, long inputTokens, long outputTokens) {
}
