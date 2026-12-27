package com.javaboard.dto.minigame;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** What a place in the snail race pays: the bet times {@code times} (2.5, 0.5). */
public record SnailPay(int place, BigDecimal times) {

    /** The places that pay anything, the first place first. */
    public static List<SnailPay> of(BigDecimal... timesByPlace) {
        var pays = new ArrayList<SnailPay>();
        for (int i = 0; i < timesByPlace.length; i++) {
            if (timesByPlace[i].signum() > 0) {
                pays.add(new SnailPay(i + 1, timesByPlace[i]));
            }
        }
        return List.copyOf(pays);
    }

    /** Exactly the bet comes back. */
    public boolean even() {
        return times.compareTo(BigDecimal.ONE) == 0;
    }

    /** Only a part of the bet comes back. */
    public boolean part() {
        return times.compareTo(BigDecimal.ONE) < 0;
    }
}
