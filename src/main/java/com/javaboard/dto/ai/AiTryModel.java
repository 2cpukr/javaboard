package com.javaboard.dto.ai;

/**
 * Which model answered to a try, as the screens show it.
 *
 * @param name the company and the model, and whether it is the one asked now; what it says instead when no AI was asked
 * @param took how long it took and about what a thousand of these cost; {@code null} when it was not asked
 */
public record AiTryModel(String name, String took) {

    /** For a try that asked no AI. */
    public static AiTryModel none() {
        return new AiTryModel("AI에 묻지 않음", null);
    }
}
