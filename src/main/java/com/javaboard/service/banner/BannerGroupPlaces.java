package com.javaboard.service.banner;

import com.javaboard.domain.banner.BannerGroup;
import com.javaboard.domain.banner.BannerSlot;
import com.javaboard.domain.banner.BannerSpot;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.banner.BannerGroupRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;

/**
 * Keeps a place on a kind of screen one banner group's at a time: groups that are never on together (one is switched off, or
 * one's period ends before the other's begins) may share it, so that one can be made ready to follow the other. Between the
 * home page's boxes each group has places of its own.
 */
@Component
class BannerGroupPlaces {

    private final BannerGroupRepository groups;

    BannerGroupPlaces(BannerGroupRepository groups) {
        this.groups = groups;
    }

    /** Refuses (409) the group, as it is now, those of {@code spots} another one shows in meanwhile, saying which. */
    void refuseTaken(BannerGroup group, Collection<BannerSpot> spots, String lead) {
        var now = Instant.now();
        var taken = new ArrayList<String>();
        for (var other : groups.findAllByOrderByIdAsc()) {
            var shared = other.getSpots().stream().filter(spot -> spot.slot() != BannerSlot.HOME_COLUMN && spots.contains(spot)).toList();
            if (!shared.isEmpty() && !other.getId().equals(group.getId()) && group.showsAlong(other, now)) {
                taken.add("'" + other.getName() + "' 그룹의 " + BannerSpot.labels(shared));
            }
        }
        if (!taken.isEmpty()) {
            throw new BusinessException(HttpStatus.CONFLICT, "slots", lead + String.join(", ", taken));
        }
    }
}
