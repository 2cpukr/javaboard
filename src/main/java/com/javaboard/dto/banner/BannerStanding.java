package com.javaboard.dto.banner;

import com.javaboard.domain.banner.BannerSlot;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * Whether a banner that could show now is seen, in each place of its groups that show; while none does, of the one it goes by
 * ({@code Banner.groupAt}). {@code waiting} is what alone keeps it off the
 * site whatever the places are, now or once its period begins: a group switched off or put in no place; else {@code null}.
 */
@Schema(description = "게시 중인 배너가 자리마다 실제로 보이는지")
public record BannerStanding(List<Place> places, String waiting) {

    /**
     * One place of the group {@code groupId}: {@code only} names the screens the group is put there for, {@code null} for all the place has.
     * {@code hidden} says why no visitor gets the banner there, {@code null} when some do. {@code percent} is how often it
     * shows where banners take turns ({@code 80%}), {@code null} where the first one always shows.
     */
    public record Place(Long groupId, BannerSlot slot, String only, String hidden, String percent) {
    }

    /** Why no visitor sees it anywhere; {@code null} when some do. */
    public String hidden() {
        if (places.isEmpty()) {
            return waiting;
        }
        if (places.stream().anyMatch(place -> place.hidden() == null)) {
            return null;
        }
        return same(places.stream().map(Place::hidden).toList()) ? places.getFirst().hidden() : "보이는 자리 없음";
    }

    /** How often it shows where that is the same in every place it is seen in; {@code null} when not. */
    public String percent() {
        var seen = places.stream().filter(place -> place.hidden() == null).map(place -> String.valueOf(place.percent())).toList();
        return !seen.isEmpty() && same(seen) ? places.stream().filter(place -> place.hidden() == null).findFirst().get().percent() : null;
    }

    /** Whether the places differ, so each is to be told on its own. */
    public boolean differs() {
        return places.size() > 1 && !same(places.stream().map(place -> place.hidden() + " " + place.percent()).toList());
    }

    /** Whether the first banner stays in one of its places ({@code fixedSlots}: slot names), so its number counts. */
    public boolean fixedIn(List<String> fixedSlots) {
        return places.stream().anyMatch(place -> fixedSlots.contains(place.slot().name()));
    }

    /** The places of this group. */
    public List<Place> of(Long groupId) {
        return places.stream().filter(place -> place.groupId().equals(groupId)).toList();
    }

    /** The groups it is seen in the slot with. */
    public List<Long> seenIn(BannerSlot slot) {
        return places.stream().filter(place -> place.slot() == slot && place.hidden() == null).map(Place::groupId).toList();
    }

    private static boolean same(List<String> values) {
        return values.stream().distinct().count() == 1;
    }
}
