package com.javaboard.service.mcp;

import tools.jackson.databind.JsonNode;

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

    /** Whether the app sent the argument (any value but null). */
    public boolean has(String name) {
        var value = values == null ? null : values.get(name);
        return value != null && !value.isNull();
    }
}
