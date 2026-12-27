package com.javaboard.dto.member;

import java.util.List;

/**
 * The signed-in account as the site header and sidebar show it.
 *
 * @param nickname the profile nickname, or the username for accounts without a profile (e.g. the seeded admin)
 * @param groups   the member's active groups
 * @param admin    whether the account is an administrator (links to the admin portal instead of the member page)
 * @param level    member level; administrators always count as the highest
 * @param iconUrl  where the member's nickname icon is shown from, large, {@code null} for none (then the first letter)
 * @param oneAdsense whether the member chose to see only one AdSense unit on a page (fragments/banner, 내 정보)
 */
public record MemberCardView(String username, String nickname, List<MemberGroupView> groups, boolean admin, int level,
                             String iconUrl, boolean oneAdsense) {

    /** The first letter of the nickname, shown while there is no icon. */
    public String initial() {
        return initial(nickname);
    }

    /** The first letter of any member's nickname, as {@link #initial()}. */
    public static String initial(String nickname) {
        return nickname.isEmpty() ? "?" : nickname.substring(0, nickname.offsetByCodePoints(0, 1)).toUpperCase(java.util.Locale.ROOT);
    }
}
