package com.javaboard.service.banner;

import java.util.Collection;

/**
 * A module that sells banner places, as the admin banner screens need to know it: its banners are changed on its own screen
 * only, and the banner groups it sells say so. The core provides none. Asked for when an administrator opens those screens or
 * changes a banner, so it may query ({@link PaidBanners} is the one every page of the site goes by).
 */
public interface BannerSales {

    /** The key of its admin menu, whose first page is {@code /admin/<key>}. */
    String menu();

    /** The ids of the banners paid for that are up or to come. */
    Collection<Long> soldBanners();

    /** The banner groups it sells banners in. */
    Collection<Offer> offers();

    /**
     * Sells in the banner group {@code to} from now on what it sold in {@code from}, in the caller's transaction: the first one
     * took the other's place. Its banners there follow. False when it cannot, and then nothing of its own moves.
     */
    default boolean moveTo(Long from, Long to) {
        return false;
    }

    /** A banner group on sale and how it stands in a few words, e.g. {@code 파는 중, 1주 80,000원}. */
    record Offer(Long groupId, String words) {
    }
}
