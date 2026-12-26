package com.javaboard.service.mcp;

import tools.jackson.databind.JsonNode;

import java.util.LinkedHashMap;
import java.util.Map;

/** A tool call's arguments, read with the checks every tool needs. */
public record McpArguments(JsonNode values) {

    /** A text argument, trimmed; {@code null} when missing or empty. */
    public String text(String name) {
        var value = values == null ? null : values.get(name);
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isString()) {
            throw new McpToolException(name + "은(는) 문자열이어야 합니다.");
        }
        var text = value.asString().strip();
        return text.isEmpty() ? null : text;
    }

    /** A required text argument. */
    public String requiredText(String name) {
        var text = text(name);
        if (text == null) {
            throw new McpToolException(name + "이(가) 필요합니다.");
        }
        return text;
    }

    /** A whole number argument between {@code min} and {@code max}, {@code fallback} when missing. */
    public long number(String name, long min, long max, long fallback) {
        var value = values == null ? null : values.get(name);
        if (value == null || value.isNull()) {
            return fallback;
        }
        if (!value.canConvertToLong() || !value.isIntegralNumber() || value.asLong() < min || value.asLong() > max) {
            throw new McpToolException(name + "은(는) " + min + "~" + max + " 사이의 정수여야 합니다.");
        }
        return value.asLong();
    }

    /** A true/false argument, {@code false} when missing. */
    public boolean flag(String name) {
        var value = values == null ? null : values.get(name);
        return value != null && value.isBoolean() && value.asBoolean();
    }

    /** A required whole number between {@code min} and {@code max}. */
    public long requiredNumber(String name, long min, long max) {
        if (!has(name)) {
            throw new McpToolException(name + "이(가) 필요합니다.");
        }
        return number(name, min, max, min);
    }

    /** An object argument of texts by name (numbers and true/false as their text); empty when missing. */
    public Map<String, String> texts(String name) {
        if (!has(name)) {
            return Map.of();
        }
        var value = values.get(name);
        if (!value.isObject()) {
            throw new McpToolException(name + "은(는) 이름과 값의 묶음이어야 합니다.");
        }
        var texts = new LinkedHashMap<String, String>();
        value.properties().forEach(entry -> {
            if (entry.getValue().isValueNode() && !entry.getValue().isNull()) {
                texts.put(entry.getKey(), entry.getValue().asString());
            }
        });
        return texts;
    }

    /** Whether the app sent the argument (any value but null). */
    public boolean has(String name) {
        var value = values == null ? null : values.get(name);
        return value != null && !value.isNull();
    }
}
