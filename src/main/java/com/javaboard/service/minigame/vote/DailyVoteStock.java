package com.javaboard.service.minigame.vote;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * The questions kept in stock for days without a candidate: a text file, one "A | B" a line ({@code #} begins a note).
 * A site gives its own with {@code javaboard.daily-vote.questions} (a resource, e.g. {@code classpath:minigame/my.txt}).
 */
@Component
public class DailyVoteStock {

    public record Question(String a, String b) {
    }

    private final List<Question> questions;

    public DailyVoteStock(@Value("${javaboard.daily-vote.questions:classpath:minigame/daily-vote-questions.txt}") Resource file) {
        try {
            questions = file.getContentAsString(StandardCharsets.UTF_8).lines().map(String::strip)
                    .filter(line -> !line.isEmpty() && !line.startsWith("#")).map(DailyVoteStock::question).toList();
        } catch (IOException e) {
            throw new UncheckedIOException("The daily vote's questions cannot be read: " + file, e);
        }
        if (questions.isEmpty()) {
            throw new IllegalStateException("The daily vote has no questions: " + file);
        }
    }

    private static Question question(String line) {
        var sides = line.split("\\|", -1);
        if (sides.length != 2 || !DailyVoteText.fits(sides[0].strip()) || !DailyVoteText.fits(sides[1].strip())) {
            throw new IllegalStateException("A daily vote question is \"A | B\", at most " + DailyVoteText.MAX_LENGTH
                    + " characters each: " + line);
        }
        return new Question(sides[0].strip(), sides[1].strip());
    }

    public int size() {
        return questions.size();
    }

    /** The question of a number counted on from 1; after the last one they begin again. */
    public Question at(int number) {
        return questions.get(Math.floorMod(number - 1, questions.size()));
    }
}
