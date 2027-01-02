package com.javaboard.service.banner;

import com.javaboard.domain.banner.BannerInGroup;
import com.javaboard.domain.common.ShowingStatus;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.banner.BannerRepository;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.security.menu.AdminMenuRegistry;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * What the modules that sell banner places ({@link BannerSales}) have to do with the admin banner screens: which banners are
 * theirs to change, which groups are on sale, and what to say before paid banners are taken off the site with their place or
 * group.
 */
@Service
public class BannerSalesDesk {

    private final List<BannerSales> sales;
    private final BannerRepository banners;
    private final AdminMenuRegistry menus;
    private final AdminMenuAccess access;
    private final DisplayTime displayTime;

    public BannerSalesDesk(List<BannerSales> sales, BannerRepository banners, AdminMenuRegistry menus, AdminMenuAccess access,
                       DisplayTime displayTime) {
        this.sales = sales;
        this.banners = banners;
        this.menus = menus;
        this.access = access;
        this.displayTime = displayTime;
    }

    /** The screen that sells it; {@code href} is {@code null} for an administrator who may not open that screen. */
    public record Seller(String name, String href) {
    }

    /** A group on sale: its words ({@link BannerSales.Offer}) and the way to the screen that sells it. */
    public record OnSale(String words, String href, String why, BannerSales.Fix fix) {
    }

    /** The banners paid for in a group: their ids, and when the last of them ends as a form has it, empty for never. */
    public record PaidIn(String banners, String until) {
    }

    /** By banner id: who changes the banners paid for that are up or to come. */
    @Transactional(readOnly = true)
    public Map<Long, Seller> sellers() {
        var sellers = new HashMap<Long, Seller>();
        for (var sale : sales) {
            var seller = new Seller(menus.label(sale.menu()), href(sale));
            sale.soldBanners().forEach(id -> sellers.put(id, seller));
        }
        return sellers;
    }

    /** By banner group id: how each group on sale stands. */
    @Transactional(readOnly = true)
    public Map<Long, OnSale> offers() {
        var offers = new HashMap<Long, OnSale>();
        for (var sale : sales) {
            var href = href(sale);
            sale.offers().forEach(offer -> offers.put(offer.groupId(), new OnSale(offer.words(), href, offer.why(), offer.fix())));
        }
        return offers;
    }

    private String href(BannerSales sale) {
        return access.canRead(sale.menu()) ? "/admin/" + sale.menu() : null;
    }

    /** Refuses (409) to change a banner paid for that is up or to come: the one who paid is owed it. */
    void refuse(Long banner) {
        for (var sale : sales) {
            if (sale.soldBanners().contains(banner)) {
                throw new BusinessException(HttpStatus.CONFLICT, "돈을 받은 광고입니다. '" + menus.label(sale.menu()) + "'에서만 바꾸거나 내릴 수 있습니다.");
            }
        }
    }

    /** By banner group id: {@link #telling} of the banners paid for in it, for a group to be switched off or moved. */
    @Transactional(readOnly = true)
    public Map<Long, String> tellingByGroup() {
        return paid().stream().collect(Collectors.groupingBy(one -> one.group().getId(),
                Collectors.collectingAndThen(Collectors.toList(), sold -> telling(sold, "이 그룹에"))));
    }

    /** By banner group id: the banners paid for that are in it, on or off, for a group about to show in its stead. */
    @Transactional(readOnly = true)
    public Map<Long, PaidIn> paidByGroup() {
        return sold().stream().collect(Collectors.groupingBy(one -> one.group().getId(), Collectors.collectingAndThen(Collectors.toList(), some -> {
            var ends = some.stream().map(one -> one.banner().getEndsAt()).toList();
            return new PaidIn(some.stream().map(one -> String.valueOf(one.banner().getId())).collect(Collectors.joining(" ")),
                    ends.contains(null) ? "" : displayTime.toInput(Collections.max(ends)));
        })));
    }

    /** The banners paid for that are up or to come, in each of their groups. */
    private List<BannerInGroup> sold() {
        var ids = new ArrayList<Long>();
        sales.forEach(sale -> ids.addAll(sale.soldBanners()));
        return ids.isEmpty() ? List.of() : BannerInGroup.inOrder(banners.findAllWithGroups(ids));
    }

    /** {@link #sold} in the groups that show or are to; in the one a banner goes by while none is. */
    List<BannerInGroup> paid() {
        var now = Instant.now();
        return sold().stream().filter(one -> one.group() == one.banner().groupAt(now)
                || one.group().isShowingAt(now) || one.group().statusAt(now) == ShowingStatus.SCHEDULED).toList();
    }

    /**
     * What an administrator is told before these banners are taken off the site: how many there are {@code where}, and until
     * when: {@code 돈 받은 광고 1개가 이 위치에 나오고 있습니다(01-13까지).}; {@code null} for none.
     */
    String telling(Collection<BannerInGroup> sold, String where) {
        if (sold.isEmpty()) {
            return null;
        }
        var now = Instant.now();
        var until = sold.stream().map(one -> one.banner().getEndsAt()).filter(Objects::nonNull).max(Comparator.naturalOrder()).map(displayTime::lastDay)
                .map(day -> "(" + day.substring(5) + "까지)").orElse("");
        return "돈 받은 광고 " + sold.stream().map(BannerInGroup::banner).distinct().count() + "개가 " + where
                + (sold.stream().anyMatch(one -> one.isOnSiteAt(now)) ? " 나오고 있습니다" : " 나올 예정입니다") + until + ".";
    }
}
