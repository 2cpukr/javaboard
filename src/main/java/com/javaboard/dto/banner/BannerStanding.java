package com.javaboard.dto.banner;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Whether a banner that could show now is seen: {@code hidden} says why no visitor gets it, {@code null} when some do.
 * {@code percent} is how often it shows where banners take turns ({@code 80%}), {@code null} where the first one
 * always shows.
 */
@Schema(description = "게시 중인 배너가 실제로 보이는지")
public record BannerStanding(String hidden, String percent) {

    /** Seen, or not to show at all now. */
    public static final BannerStanding PLAIN = new BannerStanding(null, null);
}
