package com.javaboard.service.answer;

import com.javaboard.dto.common.HiddenCharacters;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

/** An AI's answer as it is shown: a few sentences of plain text, each from posts it was given. */
record WrittenAnswer(List<Sentence> sentences) {

    /** @param posts the numbers the posts had in the question, from 1 */
    record Sentence(String text, List<Integer> posts) {
    }

    /** The longest answer paid for. */
    static final int MAX_ANSWER_TOKENS = 800;
    static final int MAX_SENTENCES = 5;
    private static final int MAX_TEXT = 300;

    /** Without sentences when the posts say nothing of it; a sentence that names none of the {@code given} posts is left out. */
    static WrittenAnswer of(JsonNode answer, int given) {
        var sentences = new ArrayList<Sentence>();
        for (var written : answer.path("sentences")) {
            var text = HiddenCharacters.shown(written.path("text").asString("").replaceAll("\\s+", " "), MAX_TEXT);
            var posts = written.path("posts").valueStream().filter(JsonNode::canConvertToInt).map(JsonNode::intValue)
                    .filter(number -> number >= 1 && number <= given).distinct().toList();
            if (!text.isEmpty() && !posts.isEmpty() && sentences.size() < MAX_SENTENCES) {
                sentences.add(new Sentence(text, posts));
            }
        }
        return new WrittenAnswer(List.copyOf(sentences));
    }
}
