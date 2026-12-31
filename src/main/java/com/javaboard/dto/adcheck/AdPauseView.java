package com.javaboard.dto.adcheck;

/**
 * How long the AI's finding stops a member from writing.
 *
 * @param first  hours the first time; {@code second} the second, {@code third} from the third on
 * @param days   for how long a time counts
 */
public record AdPauseView(boolean on, int first, int second, int third, int days) {
}
