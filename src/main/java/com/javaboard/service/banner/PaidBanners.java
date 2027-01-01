package com.javaboard.service.banner;

import java.util.Collection;

/**
 * A module that puts up banners somebody paid for (a site that sells its banner places): the site and the app mark them
 * "광고". The core provides none. Read with the banners of the site pages ({@link SiteBanners}), so what changes the answer
 * goes through {@link PlacedBanners}, which refreshes them. What the admin screens say of a sale is {@link BannerSales}.
 */
public interface PaidBanners {

    /** The ids of the banners paid for; those no longer shown may be left out. */
    Collection<Long> paidBanners();
}
