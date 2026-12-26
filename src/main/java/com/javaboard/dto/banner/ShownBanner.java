package com.javaboard.dto.banner;

/**
 * A banner as a site page draws it ({@code fragments/banner}): an image (with {@code clickUrl} when it links
 * somewhere) or an AdSense unit. {@code place} is what the browser tells it by (BannerPlace, {@code 12-HOME_TOP}).
 * The image's own width and height keep its room on the page until it arrives; {@code null} when not known.
 */
public record ShownBanner(Long id, String place, boolean image, String imageUrl, Integer imageWidth, Integer imageHeight,
                          String imageAlt, String clickUrl, boolean newWindow, String adsenseClient, String adsenseSlot) {
}
