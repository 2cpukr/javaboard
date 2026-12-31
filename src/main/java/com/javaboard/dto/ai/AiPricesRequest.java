package com.javaboard.dto.ai;

import java.util.Map;

/** Each model's price by its id: dollars for a million tokens read and written. */
public record AiPricesRequest(Map<String, Price> prices) {

    public record Price(String input, String output) {
    }

    public AiPricesRequest {
        prices = prices == null ? Map.of() : prices;
    }
}
