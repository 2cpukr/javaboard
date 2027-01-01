package com.javaboard.dto.banner;

/**
 * A banner as a site page draws it ({@code fragments/banner}): an image (with {@code clickUrl} when it links
 * somewhere) or an AdSense unit. {@code place} is what the browser tells it by (BannerPlace, {@code 12-HOME_TOP}).
 * {@code instead} is the image banner shown in an AdSense unit's place when the visitor's ad blocker blocks the unit
 * ({@code null}: the place has none).
 * {@code paid}: somebody paid for it (PaidBanners), so it is marked "광고".
 * The image's own width and height keep its room on the page until it arrives; {@code null} when not known.
 */
public record ShownBanner(Long id, String place, boolean image, String imageUrl, Integer imageWidth, Integer imageHeight,
                          String imageAlt, String clickUrl, boolean newWindow, String adsenseClient, String adsenseSlot,
                          boolean paid, ShownBanner instead) {

    /** This AdSense unit with {@code own} to show instead when it is blocked. */
    public ShownBanner orWhenBlocked(ShownBanner own) {
        return new ShownBanner(id, place, image, imageUrl, imageWidth, imageHeight, imageAlt, clickUrl, newWindow,
                adsenseClient, adsenseSlot, paid, own);
    }
}
