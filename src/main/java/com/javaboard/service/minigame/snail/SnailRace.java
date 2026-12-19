package com.javaboard.service.minigame.snail;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

/**
 * Who wins a race and what a bet pays. The order is drawn on the server when the member bets (every snail as likely
 * to win), never in the browser, which only shows it running.
 */
@Component
public class SnailRace {

    private final SnailSettings settings;
    private final Random random;

    @Autowired
    public SnailRace(SnailSettings settings) {
        this(settings, new SecureRandom());
    }

    SnailRace(SnailSettings settings, Random random) {
        this.settings = settings;
        this.random = random;
    }

    /** The snails (1..{@code snails}) in the order they finish, the winner first. */
    public List<Integer> run(int snails) {
        var order = new ArrayList<>(IntStream.rangeClosed(1, snails).boxed().toList());
        Collections.shuffle(order, random);
        return List.copyOf(order);
    }

    /** What a bet of {@code bet} on the snail finishing {@code place} (1 = first) pays back; 0 = nothing. */
    public long payout(int place, long bet) {
        return switch (place) {
            case 1 -> bet * settings.firstTimes();
            case 2 -> bet * settings.secondTimes();
            case 3 -> settings.thirdPoints();
            default -> 0;
        };
    }
}
