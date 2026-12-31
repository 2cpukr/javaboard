package com.javaboard.service.adcheck;

import com.javaboard.dto.common.HiddenCharacters;
import tools.jackson.databind.JsonNode;

import java.util.Optional;

/**
 * What an AI thinks of a post or comment.
 *
 * @param score  how much it looks like an advertisement, 0 to 100
 * @param reason why, plain text cut to its room
 * @param inPhoto what makes it one is mainly in its photo
 */
record AdVerdict(int score, String reason, boolean inPhoto) {

    /** The longest answer paid for. */
    static final int MAX_ANSWER_TOKENS = 400;
    private static final int MAX_REASON = 200;
    private static final String NO_REASON = "까닭을 적지 않았습니다.";

    /** Empty when it did not answer as told. */
    static Optional<AdVerdict> of(JsonNode answer) {
        var score = answer.path("score");
        if (!score.isIntegralNumber() || !score.canConvertToInt() || score.intValue() < 0 || score.intValue() > 100) {
            return Optional.empty();
        }
        var reason = HiddenCharacters.shown(answer.path("reason").asString("").replaceAll("\\s+", " "), MAX_REASON);
        return Optional.of(new AdVerdict(score.intValue(), reason.isEmpty() ? NO_REASON : reason, answer.path("photo").asBoolean(false)));
    }
}
