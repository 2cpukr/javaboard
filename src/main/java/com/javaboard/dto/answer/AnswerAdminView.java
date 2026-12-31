package com.javaboard.dto.answer;

import com.javaboard.domain.answer.ListAnswers;
import com.javaboard.dto.settings.SiteSettingRow;

import java.util.List;

/**
 * The admin screen AI 답 보기.
 *
 * @param pgvector the extension's version; {@code null} when posts cannot be found by meaning here
 * @param problem  why the last vectors were not made; {@code null} when they were
 * @param hasKey   whether the service that makes them can be asked
 */
public record AnswerAdminView(List<Place> boards, String pgvector, String model, boolean hasKey, long stored, String problem,
                              List<SiteSettingRow.Card> limits, List<SiteSettingRow.Card> prompts, long usedToday, boolean answers) {

    /**
     * @param made how many of its posts have their numbers
     * @param of   how many may be sent
     * @param cost about what sending all of them costs, e.g. {@code $0.013}
     */
    public record Place(Long id, String name, ListAnswers audience, long made, long of, String cost) {
    }
}
