package com.javaboard.dto.banner;

/**
 * A banner as a site page draws it ({@code fragments/banner}): an image (with {@code clickUrl} when it links
 * somewhere) or an AdSense unit. {@code place} is what the browser tells it by (BannerPlace, {@code 12-HOME_TOP}).
 */
public record ShownBanner(Long id, String place, boolean image, String imageUrl, String imageAlt, String clickUrl,
                          boolean newWindow, String adsenseClient, String adsenseSlot) {
}
