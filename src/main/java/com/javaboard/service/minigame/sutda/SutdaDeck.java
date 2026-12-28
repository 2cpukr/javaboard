package com.javaboard.service.minigame.sutda;

import com.javaboard.dto.minigame.SutdaCard;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.List;
import java.util.Random;

/** Deals the cards of a round of 섯다, on the server and all alike likely; the browser only shows them. */
@Component
public class SutdaDeck {

    private final Random random = new SecureRandom();

    /** Four different card numbers: the member's two, then the computer's. */
    public List<Integer> deal() {
        return random.ints(0, SutdaCard.COUNT).distinct().limit(4).boxed().toList();
    }
}
